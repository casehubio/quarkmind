package io.quarkmind.sc2.real;

import SC2APIProtocol.Debug;
import SC2APIProtocol.Raw;
import SC2APIProtocol.Sc2Api;
import com.github.ocraft.s2client.protocol.game.Difficulty;
import com.github.ocraft.s2client.protocol.game.PlayerType;
import com.github.ocraft.s2client.protocol.game.Race;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import com.github.ocraft.s2client.protocol.response.ResponseObservation;
import io.quarkmind.sc2.GameResult;
import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Quarkus-native SC2 WebSocket transport — raw socket implementation.
 *
 * <p>Uses a plain {@link Socket} with manual WebSocket frame encoding (RFC 6455).
 * Avoids the JDK {@code java.net.http.WebSocket} API, which requires an HTTP
 * client layer that complicates testing and adds unnecessary overhead for a
 * simple binary framing protocol over a single local socket.
 *
 * <p>Thread safety invariant: {@link #sendSync} may only be called from the game
 * loop virtual thread. {@link #quit()} is safe from any thread — it sets a flag
 * and interrupts.
 */
@IfBuildProfile(anyOf = {"sc2", "emulated-sc2"})
@ApplicationScoped
public class QuarkusSC2Transport {

    private static final Logger log = Logger.getLogger(QuarkusSC2Transport.class);

    // ---------------------------------------------------------------------------
    // Configuration
    // ---------------------------------------------------------------------------

    @ConfigProperty(name = "starcraft.sc2.port",                     defaultValue = "8168")
    public int sc2Port;

    @ConfigProperty(name = "starcraft.sc2.map",                      defaultValue = "TorchesAIE_v4")
    public String mapName;

    @ConfigProperty(name = "starcraft.sc2.difficulty",               defaultValue = "VERY_EASY")
    public String difficultyStr;

    @ConfigProperty(name = "starcraft.sc2.ai.race",                  defaultValue = "RANDOM")
    public String aiRaceStr;

    @ConfigProperty(name = "starcraft.sc2.race",                     defaultValue = "PROTOSS")
    public String botRaceStr;

    @ConfigProperty(name = "starcraft.sc2.connect.retry",            defaultValue = "60")
    public int connectRetryCount;

    @ConfigProperty(name = "starcraft.sc2.connect.retry-interval-ms", defaultValue = "5000")
    public int connectRetryIntervalMs;

    /** SC2's own random seed for the game. Empty: SC2 picks one. The recorders make this object themselves, hence the system property. */
    @ConfigProperty(name = "starcraft.sc2.random-seed")
    public java.util.Optional<Integer> randomSeed = java.util.Optional.ofNullable(Integer.getInteger("starcraft.sc2.random-seed"));

    // ---------------------------------------------------------------------------
    // Thread / lifecycle state
    // ---------------------------------------------------------------------------

    private volatile Thread gameLoopThread;
    private volatile boolean running = false;
    private final AtomicBoolean quitting = new AtomicBoolean(false);
    private String baseBuild = "unknown";

    /** Set for all recorders by the Maven profile sc2, off in normal games. */
    public  boolean removeOpponent = Boolean.getBoolean("starcraft.sc2.remove-opponent");
    private boolean mapRevealed;
    private long    sparedTownHall;

    @ConfigProperty(name = "starcraft.sc2.skip-launch", defaultValue = "false")
    public boolean skipProcessLaunch;
    @ConfigProperty(name = "starcraft.sc2.executable-path")
    public java.util.Optional<String> executablePathOverride = java.util.Optional.empty();


    // ---------------------------------------------------------------------------
    // Socket / I/O state (owned by game loop virtual thread after connect())
    // ---------------------------------------------------------------------------

    private Socket socket;
    private OutputStream socketOut;

    /** One-in-flight: game loop polls, response reader puts. */
    private final SynchronousQueue<byte[]> responseQueue = new SynchronousQueue<>();

    /** Background reader thread that pulls frames off the socket. */
    private Thread readerThread;
    private Process sc2Process;


    // ---------------------------------------------------------------------------
    // Public lifecycle
    // ---------------------------------------------------------------------------

    public void connect() {
        try {
            quitting.set(false);
            if (!skipProcessLaunch) {
                launchSC2();
                ActionTranslator.useAbilityIdsOf(baseBuild);
            }
            tcpProbe(sc2Port);
            openSocket(sc2Port);
            io.quarkmind.sc2.SC2WebSocketCodec.performClientHandshake(
                socketOut, socket.getInputStream(), sc2Port);
            startFrameReader();
            Sc2Api.Response pong = sendSync(
                Sc2Api.Request.newBuilder().setPing(Sc2Api.RequestPing.getDefaultInstance()).build(),
                Duration.ofSeconds(30));
            log.infof("[SC2] Connected (status=%s)", pong.getStatus());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("[SC2] connect() interrupted", e);
        } catch (Exception e) {
            throw new RuntimeException("[SC2] Failed to connect: " + e.getMessage(), e);
        }
    }

    /** Send {@code RequestCreateGame}. {@code realtime} NOT set — step-based control. */
    public void createGame() {
        if (removeOpponent && randomSeed.isEmpty()) {
            throw new IllegalStateException("a recording needs a known seed, or it can never be repeated: -Dstarcraft.sc2.random-seed=1");
        }
        Path mapFile = Path.of(System.getProperty("user.home"), ".quarkmind", "maps", mapName + ".SC2Map");
        Sc2Api.RequestCreateGame.Builder game = Sc2Api.RequestCreateGame.newBuilder()
            .setLocalMap(Sc2Api.LocalMap.newBuilder()
                .setMapPath(mapFile.toAbsolutePath().toString()).build())
            .addPlayerSetup(Sc2Api.PlayerSetup.newBuilder()
                .setType(Sc2Api.PlayerType.Participant).build())
            .addPlayerSetup(Sc2Api.PlayerSetup.newBuilder()
                .setType(Sc2Api.PlayerType.Computer)
                .setRace(Race.valueOf(aiRaceStr).toSc2Api())
                .setDifficulty(Difficulty.valueOf(difficultyStr).toSc2Api()).build());
        randomSeed.ifPresent(game::setRandomSeed);
        Sc2Api.Request req = Sc2Api.Request.newBuilder().setCreateGame(game).build();
        try {
            sendSync(req, Duration.ofSeconds(60));
        } catch (Exception e) {
            throw new RuntimeException("[SC2] createGame() failed: " + e.getMessage(), e);
        }
    }

    /** Send {@code RequestJoinGame} with {@code InterfaceOptions.raw=true}. */
    public void joinGame() {
        Sc2Api.Request req = Sc2Api.Request.newBuilder()
            .setJoinGame(Sc2Api.RequestJoinGame.newBuilder()
                .setRace(Race.valueOf(botRaceStr).toSc2Api())
                .setOptions(Sc2Api.InterfaceOptions.newBuilder().setRaw(true).build())
                .build())
            .build();
        try {
            sendSync(req, Duration.ofSeconds(60));
        } catch (Exception e) {
            throw new RuntimeException("[SC2] joinGame() failed: " + e.getMessage(), e);
        }
    }

    public void runGameLoop(SC2FrameCallback callback) {
        gameLoopThread = Thread.ofVirtual()
            .name("sc2-game-loop")
            .start(() -> gameLoop(callback));
    }

    public void quit() {
        quitting.set(true);
        Thread t = gameLoopThread;
        if (t != null) t.interrupt();
    }

    public boolean isRunning() { return running; }

    @PreDestroy
    public void shutdown() {
        quit();
        if (gameLoopThread == null) {terminateSC2Process();}   // otherwise the game loop does it when it ends
    }

    // ---------------------------------------------------------------------------
    // Game loop (virtual thread)
    // ---------------------------------------------------------------------------

    private void gameLoop(SC2FrameCallback callback) {
        running = true;
        boolean gameStarted = false;
        GameResult gameResult = GameResult.UNKNOWN;
        try {
            Sc2Api.Response infoResp = sendSync(
                Sc2Api.Request.newBuilder().setGameInfo(Sc2Api.RequestGameInfo.getDefaultInstance()).build(),
                Duration.ofSeconds(60));
            ResponseGameInfo gameInfo = ResponseGameInfo.from(infoResp);
            int localPlayerId = extractLocalPlayerId(gameInfo);
            callback.onGameStart(gameInfo);
            gameStarted = true;

            while (!quitting.get() && !Thread.currentThread().isInterrupted()) {
                Sc2Api.Response obsResp = sendSync(
                    Sc2Api.Request.newBuilder()
                        .setObservation(Sc2Api.RequestObservation.getDefaultInstance()).build(),
                    Duration.ofSeconds(5));

                if (obsResp.getStatus() != Sc2Api.Status.in_game) {
                    // Natural game end — extract player result from final response
                    gameResult = extractResult(obsResp, localPlayerId);
                    break;
                }

                ResponseObservation ro = ResponseObservation.from(obsResp);
                Observation obs = ro.getObservation();
                callback.onStep(obs);
                if (removeOpponent) {removeOpponent(obsResp.getObservation().getObservation().getRawData().getUnitsList());}

                sendSync(Sc2Api.Request.newBuilder()
                    .setStep(Sc2Api.RequestStep.newBuilder().setCount(1).build()).build(),
                    Duration.ofSeconds(5));
            }
        } catch (InterruptedException e) {
            log.debug("[SC2] Game loop interrupted (quit requested)");
        } catch (Exception e) {
            log.errorf("[SC2] Game loop error: %s", e.getMessage());
        } finally {
            // onGameEnd before running=false: within this thread, program order guarantees
            // lastOutcome is set before running=false. The volatile write to running establishes
            // happens-before with gameTick()'s volatile read of running, so lastOutcome is
            // visible to gameTick() by the time it observes !isConnected().
            if (gameStarted) callback.onGameEnd(gameResult);
            running = false;
            try {
                sendSync(Sc2Api.Request.newBuilder()
                    .setQuit(Sc2Api.RequestQuit.getDefaultInstance()).build(),
                    Duration.ofSeconds(5));
            } catch (Exception ignored) {}
            closeSocket();
            terminateSC2Process();
            gameLoopThread = null;
        }
    }

    /**
     * Finds the local player's ID from game info — the entry with type PARTICIPANT.
     *
     * <p>Assumes exactly one PARTICIPANT entry (single bot vs AI). In that case
     * {@code getPlayersInfo()} always yields exactly one PARTICIPANT; {@code findFirst()}
     * on an unordered {@code Set} is deterministic.
     *
     * <p>Falls back to 1 if no PARTICIPANT entry is found. The fallback silently produces
     * a wrong result for multi-participant games (e.g. bot-vs-bot). That use case is outside
     * current project scope but should be revisited if it ever becomes relevant.
     */
    static int extractLocalPlayerId(ResponseGameInfo gameInfo) {
        return gameInfo.getPlayersInfo().stream()
            .filter(pi -> pi.getPlayerType().map(t -> t == PlayerType.PARTICIPANT).orElse(false))
            .mapToInt(com.github.ocraft.s2client.protocol.game.PlayerInfo::getPlayerId)
            .findFirst()
            .orElse(1);
    }

    /**
     * Extracts the game result for the local player from the final observation response.
     * Returns {@link GameResult#UNKNOWN} if the response cannot be parsed or contains no
     * player result for the given player ID.
     */
    static GameResult extractResult(Sc2Api.Response obsResp, int localPlayerId) {
        try {
            ResponseObservation ro = ResponseObservation.from(obsResp);
            return ro.getPlayerResults().stream()
                .filter(pr -> pr.getPlayerId() == localPlayerId)
                .map(pr -> switch (pr.getResult()) {
                    case VICTORY   -> GameResult.WIN;
                    case DEFEAT    -> GameResult.LOSS;
                    case TIE       -> GameResult.TIE;
                    case UNDECIDED -> GameResult.UNKNOWN;
                })
                .findFirst()
                .orElse(GameResult.UNKNOWN);
        } catch (Exception e) {
            log.warnf("[SC2] Could not parse player result from final observation: %s", e.getMessage());
            return GameResult.UNKNOWN;
        }
    }

    // ---------------------------------------------------------------------------
    // Called from SC2BotAgent.onStep() — game loop thread only
    // ---------------------------------------------------------------------------

    public void sendActions(List<ResolvedCommand> commands) throws InterruptedException {
        sendActionRaw(buildActionRequest(commands, false));
    }

    public List<SC2APIProtocol.Error.ActionResult> sendActionsWithResults(
            List<ResolvedCommand> commands) throws InterruptedException {
        return sendActionsWithResults(commands, false);
    }

    public List<SC2APIProtocol.Error.ActionResult> sendActionsWithResults(
            List<ResolvedCommand> commands, boolean queueCommand) throws InterruptedException {
        Sc2Api.Response response = sendActionRaw(buildActionRequest(commands, queueCommand));
        if (response.hasAction()) {
            return response.getAction().getResultList();
        }
        return List.of();
    }

    private Sc2Api.RequestAction buildActionRequest(
            List<ResolvedCommand> commands, boolean queueCommand) {
        Sc2Api.RequestAction.Builder actionReq = Sc2Api.RequestAction.newBuilder();
        for (ResolvedCommand cmd : commands) {
            Raw.ActionRawUnitCommand.Builder unitCmd = Raw.ActionRawUnitCommand.newBuilder()
                                                                               .addUnitTags(cmd.tag().toSc2Api())
                                                                               .setAbilityId(cmd.ability().getAbilityId())
                                                                               .setQueueCommand(queueCommand);
            cmd.targetUnitTag().ifPresentOrElse(
                    unitCmd::setTargetUnitTag,
                    () -> cmd.target().ifPresent(pos -> unitCmd.setTargetWorldSpacePos(pos.toSc2Api()))
                                               );
            actionReq.addActions(Sc2Api.Action.newBuilder()
                                              .setActionRaw(Raw.ActionRaw.newBuilder().setUnitCommand(unitCmd.build()).build())
                                              .build());
        }
        return actionReq.build();
    }

    Sc2Api.Response sendActionRaw(Sc2Api.RequestAction actionReq) throws InterruptedException {
        try {
            return sendSync(Sc2Api.Request.newBuilder().setAction(actionReq).build(),
                            Duration.ofSeconds(5));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("[SC2] sendActions() failed: " + e.getMessage(), e);
        }
    }


    /**
     * For recordings: kills all the computer player has, except one town hall, without which it loses and the game ends.
     * The map is revealed first, because only units in sight can be killed. An opponent left alive out of sight changed
     * how our workers walk (#895).
     */
    private void removeOpponent(List<Raw.Unit> units) throws InterruptedException {
        if (!mapRevealed) {
            sendDebug(Sc2Api.RequestDebug.newBuilder().addDebug(Debug.DebugCommand.newBuilder().setGameState(Debug.DebugGameState.show_map)).build());
            mapRevealed = true;
        }
        if (sparedTownHall == 0) {sparedTownHall = opponentTownHall(units);}
        if (sparedTownHall == 0) {return;}
        List<Long> kill = opponentUnits(units, sparedTownHall);
        if (!kill.isEmpty()) {
            sendDebug(Sc2Api.RequestDebug.newBuilder().addDebug(Debug.DebugCommand.newBuilder()
                    .setKillUnit(Debug.DebugKillUnit.newBuilder().addAllTag(kill))).build());
        }
    }

    /** The opponent's nexus, command center or hatchery with the lowest tag, 0 if none is in sight. */
    static long opponentTownHall(List<Raw.Unit> units) {
        return units.stream().filter(u -> u.getAlliance() == Raw.Alliance.Enemy && Set.of(59, 18, 86).contains(u.getUnitType()))
                    .mapToLong(Raw.Unit::getTag).min().orElse(0);
    }

    static List<Long> opponentUnits(List<Raw.Unit> units, long spared) {
        return units.stream().filter(u -> u.getAlliance() == Raw.Alliance.Enemy && u.getTag() != spared).map(Raw.Unit::getTag).toList();
    }

    /** The request without the spared town hall: recorders have a kill step of their own. */
    static Sc2Api.RequestDebug sparing(Sc2Api.RequestDebug req, long spared) {
        var out = Sc2Api.RequestDebug.newBuilder();
        for (var command : req.getDebugList()) {
            if (!command.hasKillUnit()) {
                out.addDebug(command);
                continue;
            }
            List<Long> tags = command.getKillUnit().getTagList().stream().filter(tag -> tag != spared).toList();
            if (!tags.isEmpty()) {
                out.addDebug(Debug.DebugCommand.newBuilder().setKillUnit(Debug.DebugKillUnit.newBuilder().addAllTag(tags)));
            }
        }
        return out.build();
    }

    public void sendDebug(Sc2Api.RequestDebug req) throws InterruptedException {
        if (sparedTownHall != 0) {
            req = sparing(req, sparedTownHall);
            if (req.getDebugCount() == 0) {return;}
        }
        try {
            sendSync(Sc2Api.Request.newBuilder().setDebug(req).build(), Duration.ofSeconds(5));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("[SC2] sendDebug() failed: " + e.getMessage(), e);
        }
    }

    public Sc2Api.ResponseObservation requestObservation() throws InterruptedException {
        try {
            Sc2Api.Response resp = sendSync(
                    Sc2Api.Request.newBuilder()
                                  .setObservation(Sc2Api.RequestObservation.getDefaultInstance()).build(),
                    Duration.ofSeconds(5));
            return resp.getObservation();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("[SC2] requestObservation() failed: " + e.getMessage(), e);
        }
    }

    public Sc2Api.Status requestStep() throws InterruptedException {
        try {
            Sc2Api.Response resp = sendSync(
                    Sc2Api.Request.newBuilder()
                                  .setStep(Sc2Api.RequestStep.newBuilder().setCount(1).build()).build(),
                    Duration.ofSeconds(5));
            return resp.getStatus();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("[SC2] requestStep() failed: " + e.getMessage(), e);
        }
    }

    public Sc2Api.Status getGameStatus() throws InterruptedException {
        try {
            Sc2Api.Response resp = sendSync(
                    Sc2Api.Request.newBuilder()
                                  .setPing(Sc2Api.RequestPing.getDefaultInstance()).build(),
                    Duration.ofSeconds(5));
            return resp.getStatus();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("[SC2] getGameStatus() failed: " + e.getMessage(), e);
        }
    }

    public SC2APIProtocol.Query.ResponseQuery queryAbilities(long unitTag) throws InterruptedException {
        try {
            Sc2Api.Request req = Sc2Api.Request.newBuilder()
                                               .setQuery(SC2APIProtocol.Query.RequestQuery.newBuilder()
                                                                                          .addAbilities(SC2APIProtocol.Query.RequestQueryAvailableAbilities.newBuilder()
                                                                                                                                                           .setUnitTag(unitTag)
                                                                                                                                                           .build())
                                                                                          .build())
                                               .build();
            Sc2Api.Response resp = sendSync(req, Duration.ofSeconds(5));
            return resp.getQuery();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("[SC2] queryAbilities() failed: " + e.getMessage(), e);
        }
    }

    public Sc2Api.ResponseData requestAbilityData() throws InterruptedException {
        try {
            Sc2Api.Request req = Sc2Api.Request.newBuilder()
                                               .setData(Sc2Api.RequestData.newBuilder()
                                                                          .setAbilityId(true)
                                                                          .build())
                                               .build();
            Sc2Api.Response resp = sendSync(req, Duration.ofSeconds(10));
            return resp.getData();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("[SC2] requestAbilityData() failed: " + e.getMessage(), e);
        }
    }


    // ---------------------------------------------------------------------------
    // sendSync — core I/O primitive (game loop thread only)
    // ---------------------------------------------------------------------------

    /**
     * Write a masked WebSocket binary frame and block until the response arrives.
     *
     * <p>Client→server frames are masked per RFC 6455 §5.3. Server→client frames
     * are unmasked. The {@link SynchronousQueue} enforces depth-0 — no stale response risk.
     *
     * <p>Thread-safety invariant: only ONE thread may call {@code sendSync} at a time.
     * During the lifecycle phase (connect/createGame/joinGame) the caller thread has exclusive
     * access. During the game loop, only the game loop virtual thread calls it. These two phases
     * do not overlap, so the invariant holds without explicit synchronization on the method.
     */
    private Sc2Api.Response sendSync(Sc2Api.Request request, Duration timeout)
            throws IOException, InterruptedException, TimeoutException {
        byte[] payload = request.toByteArray();
        synchronized (socketOut) {
            socketOut.write(io.quarkmind.sc2.SC2WebSocketCodec.encodeClientFrame(payload));
            socketOut.flush();
        }
        byte[] responseBytes = responseQueue.poll(timeout.toMillis(), TimeUnit.MILLISECONDS);
        if (responseBytes == null)
            throw new TimeoutException("SC2 did not respond within " + timeout);
        Sc2Api.Response response = Sc2Api.Response.parseFrom(responseBytes);
        if (response.getErrorCount() > 0)
            throw new IOException("SC2 error: " + response.getErrorList());
        return response;
    }


    // ---------------------------------------------------------------------------
    // Background frame reader (separate virtual thread)
    // ---------------------------------------------------------------------------

    private void startFrameReader() {
        final InputStream in;
        try { in = socket.getInputStream(); } catch (IOException e) { return; }

        readerThread = Thread.ofVirtual().name("sc2-frame-reader").start(() -> {
            try {
                while (!socket.isClosed()) {
                    byte[] frame = io.quarkmind.sc2.SC2WebSocketCodec.readFrame(in);
                    if (frame == null) break; // EOF
                    try {
                        responseQueue.put(frame);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            } catch (IOException e) {
                if (!socket.isClosed()) log.debugf("[SC2] Frame reader closed: %s", e.getMessage());
            }
        });
    }

    // ---------------------------------------------------------------------------
    // WebSocket handshake over raw socket (RFC 6455)
    // ---------------------------------------------------------------------------

    private void openSocket(int port) throws IOException {
        socket = new Socket("127.0.0.1", port);
        socket.setTcpNoDelay(true);
        socketOut = socket.getOutputStream();
    }


    private void closeSocket() {
        if (readerThread != null) readerThread.interrupt();
        if (socket != null) {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    private void terminateSC2Process() {
        Process p = sc2Process;
        sc2Process = null;
        if (p == null || !p.isAlive()) {return;}
        log.info("[SC2] Process still alive after RequestQuit — destroying");
        p.destroy();
        try {
            if (!p.waitFor(5, TimeUnit.SECONDS)) {
                log.warn("[SC2] Graceful destroy timed out — force killing");
                p.destroyForcibly();
            }
        } catch (InterruptedException e) {
            p.destroyForcibly();
        }
    }


    // ---------------------------------------------------------------------------
    // SC2 process launch and port polling
    // ---------------------------------------------------------------------------

    private void launchSC2() throws IOException {
        if (isPortOpen(sc2Port)) {
            log.info("[SC2] Port already open — SC2 is running, skipping launch");
            baseBuild = resolveSC2Executable(executablePathOverride.orElse(null)).baseBuild();
            return;
        }
        SC2Executable sc2 = resolveSC2Executable(executablePathOverride.orElse(null));
        baseBuild = sc2.baseBuild();
        log.infof("[SC2] Launching: %s (build %s)", sc2.path(), baseBuild);
        sc2Process = new ProcessBuilder(sc2.path().toString(),
                                        "-listen", "127.0.0.1", "-port", String.valueOf(sc2Port), "-displayMode", "0").start();
    }

    private static boolean isPortOpen(int port) {
        try (Socket probe = new Socket()) {
            probe.connect(new InetSocketAddress("127.0.0.1", port), 200);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private void tcpProbe(int port) throws InterruptedException {
        log.infof("[SC2] Waiting for port %d (%d retries × %dms)...",
            port, connectRetryCount, connectRetryIntervalMs);
        for (int i = 0; i < connectRetryCount; i++) {
            try (Socket probe = new Socket()) {
                probe.connect(new InetSocketAddress("127.0.0.1", port), 200);
                log.infof("[SC2] Port %d open (attempt %d)", port, i + 1);
                return;
            } catch (IOException ignored) {
                Thread.sleep(connectRetryIntervalMs);
            }
        }
        throw new RuntimeException("[SC2] Port " + port + " did not open after " + connectRetryCount + " attempts");
    }

    public String baseBuild() { return baseBuild; }

    public static boolean isSC2Available() {
        Path info = Path.of(System.getProperty("user.home"),
            "Library", "Application Support", "Blizzard", "StarCraft II", "ExecuteInfo.txt");
        return Files.exists(info);
    }

    private static SC2Executable resolveSC2Executable(String overridePath) {
        if (overridePath != null && !overridePath.isBlank()) {
            Path exe = Path.of(overridePath);
            if (!Files.exists(exe)) {
                throw new RuntimeException("SC2 executable override not found: " + overridePath);
            }
            String build = "BaseUnknown";
            for (int i = 0; i < exe.getNameCount(); i++) {
                String seg = exe.getName(i).toString();
                if (seg.startsWith("Base")) {
                    build = seg;
                    break;
                }
            }
            return new SC2Executable(exe, build);
        }
        Path info = Path.of(System.getProperty("user.home"),
                            "Library", "Application Support", "Blizzard", "StarCraft II", "ExecuteInfo.txt");
        try {
            Path exe = Files.lines(info).findFirst()
                            .map(l -> l.split("=", 2)).filter(p -> p.length == 2)
                            .map(p -> Path.of(p[1].trim())).filter(Files::exists)
                            .orElseThrow(() -> new RuntimeException("SC2 not found in " + info));
            String build = "BaseUnknown";
            for (int i = 0; i < exe.getNameCount(); i++) {
                String seg = exe.getName(i).toString();
                if (seg.startsWith("Base")) {
                    build = seg;
                    break;
                }
            }
            return new SC2Executable(exe, build);
        } catch (Exception e) {
            throw new RuntimeException("Cannot resolve SC2: " + e.getMessage(), e);
        }
    }

    private record SC2Executable(Path path, String baseBuild) {}
}
