"""Builds ListRandom-numbers.SC2Map: our Torches map with a trigger of our own that makes SC2 show the numbers of its random generator (#857,
docs/sc2-random-generator.md). Reads maps/TorchesAIE_v4.SC2Map of this repo and writes only the copy, into ~/.quarkmind/maps, where the
recorders look for maps. Needs StormLib (macOS: brew install stormlib).

What the trigger does. On script loop 30, in one go so that nothing else can draw in between: 40 numbers as the game stands, then for each
entry of DRAWS GameSetSeed and 40 numbers of RandomInt(0, hi); at the end GameSetSeed(777). From loop 31 on it shows them, two loops for each
number: gas = number / 32768, then number % 32768; minerals = 1000 * (slot % 100), so that a missed loop shows.
Record it with ScriptedMapRecorderTest, -Dtrace.map=ListRandom-numbers -Dtrace.loops=1395 (docs/guides/test-catalog.md).
"""
import ctypes, os, shutil, sys

HERE = os.path.dirname(os.path.abspath(__file__))
SOURCE = os.path.join(HERE, '..', '..', 'maps', 'TorchesAIE_v4.SC2Map')
MAPS = os.path.expanduser('~/.quarkmind/maps/')
BIG, MILLION, COIN = 2 ** 30 - 1, 1000000, 1
DRAWS = [(None, BIG)] + [(s, BIG) for s in (0, 1, 2, 3, 4, 5, 8, 16, 12345, -1, 2147483647, 777)] + [(12345, MILLION), (1, MILLION), (12345, COIN), (1, COIN)]
EACH = 40
LAST_LOOP = 30 + 2 * len(DRAWS) * EACH   # the last loop that shows a number


def trigger():
    """Our part of the map script: variables and the action of a trigger that runs on every game loop."""
    draw = ''
    for seed, most in DRAWS:
        if seed is not None: draw += '        GameSetSeed(%d);\n' % seed
        draw += '        i = 0;\n        while (i < %d) {\n            gv_drawn[n] = RandomInt(0, %d);\n            n = n + 1;\n            i = i + 1;\n        }\n' % (EACH, most)
    return 'int[%d] gv_drawn;' % (len(DRAWS) * EACH), '''    if (gv_loop == 30) {
        n = 0;
''' + draw + '''        GameSetSeed(777);
    }
    if (gv_loop > 30 && gv_loop <= %d) {
        n = gv_loop - 31;
        v = gv_drawn[n / 2];
        if (n %% 2 == 0) {
            v = v / 32768;
        } else {
            v = v %% 32768;
        }
        PlayerModifyPropertyInt(1, c_playerPropMinerals, c_playerPropOperSetTo, 1000 * (n %% 100));
        PlayerModifyPropertyInt(1, c_playerPropVespene, c_playerPropOperSetTo, v);
    }''' % LAST_LOOP


def script(old, variables, action):
    """The map's own script with one trigger more."""
    nl = '\r\n' if '\r\n' in old else '\n'
    old = old.replace('\r\n', '\n')
    ours = variables + '''
int gv_loop = 0;
trigger gt_Ours;

bool gt_Ours_Func (bool testConds, bool runActions) {
    int i;
    int n;
    int v;
    if (!runActions) {
        return true;
    }
    gv_loop = gv_loop + 1;
''' + action + '''
    return true;
}

void gt_Ours_Init () {
    gt_Ours = TriggerCreate("gt_Ours_Func");
    TriggerAddEventTimePeriodic(gt_Ours, 0.0625, c_timeGame);
}

'''
    head, tail = 'void InitTriggers () {', '    gt_MeleeInitialization_Init();\n}'
    assert old.count(head) == 1 and old.count(tail) == 1
    return old.replace(tail, '    gt_MeleeInitialization_Init();\n    gt_Ours_Init();\n}').replace(head, ours + head).replace('\n', nl)


def main():
    lib = ctypes.CDLL(os.environ.get('STORMLIB', '/opt/homebrew/lib/libstorm.dylib'), use_errno=True)
    H, U, P = ctypes.c_void_p, ctypes.c_uint32, ctypes.POINTER
    lib.SFileOpenArchive.argtypes = [ctypes.c_char_p, U, U, P(H)]
    lib.SFileCloseArchive.argtypes = [H]
    lib.SFileCreateFile.argtypes = [H, ctypes.c_char_p, ctypes.c_uint64, U, U, U, P(H)]
    lib.SFileWriteFile.argtypes = [H, ctypes.c_char_p, U, U]
    lib.SFileFinishFile.argtypes = [H]
    lib.SFileOpenFileEx.argtypes = [H, ctypes.c_char_p, U, P(H)]
    lib.SFileReadFile.argtypes = [H, ctypes.c_char_p, U, P(U), H]
    lib.SFileCloseFile.argtypes = [H]
    for f in 'SFileOpenArchive SFileCloseArchive SFileCreateFile SFileWriteFile SFileFinishFile SFileOpenFileEx SFileReadFile'.split():
        getattr(lib, f).restype = ctypes.c_bool

    def ok(done, what):
        if not done: sys.exit('%s failed, error %d' % (what, ctypes.get_errno()))

    def read(archive):
        f, n, buf = H(), U(), ctypes.create_string_buffer(1 << 20)
        ok(lib.SFileOpenFileEx(archive, b'MapScript.galaxy', 0, ctypes.byref(f)), 'open script')
        lib.SFileReadFile(f, buf, len(buf), ctypes.byref(n), None)
        lib.SFileCloseFile(f)
        return buf.raw[:n.value].decode()

    path = MAPS + 'ListRandom-numbers.SC2Map'
    os.makedirs(MAPS, exist_ok=True)
    shutil.copyfile(SOURCE, path)
    a, f = H(), H()
    ok(lib.SFileOpenArchive(path.encode(), 0, 0, ctypes.byref(a)), 'open map')
    text = script(read(a), *trigger())
    data = text.encode()
    ok(lib.SFileCreateFile(a, b'MapScript.galaxy', 0, len(data), 0, 0x80000200, ctypes.byref(f)), 'replace script')
    ok(lib.SFileWriteFile(f, data, len(data), 2), 'write script')
    ok(lib.SFileFinishFile(f), 'finish script')
    assert read(a) == text
    ok(lib.SFileCloseArchive(a), 'close map')
    print(path, len(data), 'bytes of script, read back the same; numbers shown until loop', LAST_LOOP)


if __name__ == '__main__':
    main()
