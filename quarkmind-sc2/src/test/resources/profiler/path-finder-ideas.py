#!/usr/bin/env python3
"""
The failed ideas for path-finder.py, as code (#916): nobody has to try one again by hand, and one that becomes right shows itself. Six did.

An idea is a change of the script's own text. compare-walks.py --ideas (about three minutes) runs each on all clean walks from patch to patch
and on every eighth of the others, and writes path-finder-ideas.txt: exact walks won, lost, wrong loops. Run it after every change of
path-finder.py; compare-walks.py --check fails while the file belongs to another state of the script.

A new row in "What does not work" (docs/sc2-dead-ends.md) needs an entry here in the same commit: in IDEAS, or in
NO_CODE with the reason. The number is the row's.
"""
import hashlib, os, re, types

SEARCH = "                to = nearest(at, left, right)\n"
FAR = "                far = gone + far_off(at, to)\n"
REST = "heapq.heappush(heap, (far + far_off(to, self.target),"
NET = "class Net:\n"
CELLS = "        self.cells = [c for c, _ in cells]\n"
LAST = "            elif way and way[0] == last and n.clear(pos, n.target): way = []\n"

OFF = "    return p, pushed(p, (min(c[0], n[0]), max(c[0], n[0]), min(c[1], n[1]), max(c[1], n[1])), RADIUS)\n"
WHOLE = "    if len(shape) == 4: return p, side_by_side(p, shape, bottom, '%s')\n"
SIDES = '''def side_by_side(p, shape, bottom, order):
    """The point pushed out to 1280 fp, off the bottom, right, top and left side on the map in the order given, as kept_off does it."""
    m = lambda y: MIRROR - y if bottom else y
    x0, x1, y0, y1 = min(x for x, _ in shape), max(x for x, _ in shape), min(m(y) for _, y in shape), max(m(y) for _, y in shape)
    p = p[0], m(p[1])
    for s in order:
        side, before = {'b': ((x0, x1, y0, y0), p[0] < x0), 'r': ((x1, x1, y0, y1), p[1] < y0), 't': ((x0, x1, y1, y1), p[0] > x1), 'l': ((x0, x0, y0, y1), p[1] > y1)}[s]
        if not before: p = pushed(p, side, RADIUS)
    return p[0], m(p[1])


'''
AREA = '''def one_area(cells, goal):
    """The target's triangles as one area, with no edges inside."""
    sides = {e for c, o in cells if o == goal for e in ring(c)}
    edge = {a: b for a, b in sides if (b, a) not in sides}
    line = [next(iter(edge))]
    while edge[line[-1]] != line[0]: line.append(edge[line[-1]])
    assert len(line) == len(edge) and all(orient(a, b, c) >= 0 for a, b, c in zip(line, line[1:] + line[:1], line[2:] + line[:2]))
    return [(c, o) for c, o in cells if o != goal] + [(tuple(line), goal)]


'''
MEETS = '''def meets(a, t, l, r):
    """Where the line from a to t meets the edge, or the end nearer to it."""
    dx, dy, ex, ey = t[0] - a[0], t[1] - a[1], r[0] - l[0], r[1] - l[1]
    if dx * ey == dy * ex: return nearest(a, l, r)
    u = max(0, min(1, ((a[1] - l[1]) * dx - (a[0] - l[0]) * dy) / (ey * dx - ex * dy)))
    return round(l[0] + u * ex), round(l[1] + u * ey)


'''
OVER = '''def over(a, t, l, r):
    """The place on the edge with the shortest way from a over it to t, as if t lay on the other side."""
    ex, ey = r[0] - l[0], r[1] - l[1]
    along = lambda p: ((p[0] - l[0]) * ex + (p[1] - l[1]) * ey) / (ex * ex + ey * ey)
    ha, ht = (abs(ex * (p[1] - l[1]) - ey * (p[0] - l[0])) for p in (a, t))
    if ha + ht == 0: return nearest(a, l, r)
    u = max(0, min(1, along(a) + (along(t) - along(a)) * ha / (ha + ht)))
    return round(l[0] + u * ex), round(l[1] + u * ey)


'''
TIGHT = '''def to_edge(pos, gates, l, r):
    """The shortest way from pos through the gates to the edge, and where it ends."""
    long = lambda line: sum(far_off(a, b) for a, b in zip(line, line[1:]))
    ends = {l, r} | {nearest(v, l, r) for v in [pos] + funnel(pos, gates, l) + funnel(pos, gates, r) if v not in (l, r)}
    return min((long([pos] + funnel(pos, gates, q)), q) for q in ends)


'''
NEAR_WALL = '''def near_wall(n, pos, way):
    """Within 1226 fp of a footprint, and the line to the next point but one passes every footprint by 795 fp."""
    if len(way) < 2: return False
    shapes = [SHAPES[k] for k in n.closed if k[0] != 'G']
    if min(math.dist(pos, nearest(pos, a, b)) for s in shapes for a, b in ring(s)) > 1226: return False
    return not any(cross(pos, way[1], a, b) or math.dist(a, nearest(a, pos, way[1])) < 795 for s in shapes for a, b in ring(s))


'''
OTHER = '''def other(a, b, ends, reach):
    """The same edge a to b, shortened by another clearance at each end that is shortened at all."""
    d = math.dist(a, b)
    cut = [min(reach, .49 * d) / d if math.dist(p, q) > 1 else 0 for p, q in zip((a, b), ends)]
    return [(round(p[0] + (q[0] - p[0]) * c), round(p[1] + (q[1] - p[1]) * c)) for p, q, c in ((a, b, cut[0]), (b, a, cut[1]))]


'''
AT_EDGE = '''def at_edge(a, t):
    """Where the line from a to a patch's centre t meets the patch."""
    dx, dy = abs(a[0] - t[0]), abs(a[1] - t[1])
    if dx <= 4096 and dy <= 2048: return a
    num, den = (4096, dx) if 4096 * dy < 2048 * dx else (2048, dy)
    return t[0] + (a[0] - t[0]) * num // den, t[1] + (a[1] - t[1]) * num // den


'''
GATES = '''    def through(self, a, b):
        """Whether the line from a to b crosses every shortened edge where it crosses the whole one."""
        for i in list(self.next):
            for k, left, right in self.next[i]:
                p, q = [c for c in self.cells[i] if c in self.cells[k]]
                if cross(a, b, p, q) and not cross(a, b, left, right): return False
        return True

'''
AGAIN = "and not n.same_way(pos, way):"
PUSH = "    if p[0] >= x0: p = pushed(p, (x0, x1, y0, y0))\n    for side in ((x1, x1, y0, y1), (x0, x1, y1, y1), (x0, x0, y0, y1)): p = pushed(p, side)\n"
UNORDERED = ("((1 << late[p]) if PARTS['order'] else tilt * p[0] * p[1])", "tilt * p[0] * p[1]")
TILT = "-1 if bottom else 1\n    n = 1 <<"

# row, what is changed, [(text of path-finder.py, what stands there instead)]
IDEAS = [
    (1, 'every side of the target that touches another footprint is shut',
     [("            if (b, a) not in edges: continue\n", "            if (b, a) not in edges: continue\n            if not home and any(on(c, d, a) and on(c, d, b) for c, d in ring(self.goal)) and any(on(c, d, p) for k in self.closed for c, d in ring(SHAPES[k]) for p in (a, b)): continue\n")]),
    (3, 'corners on the side of an earlier patch left out of every patch, not only the target',
     [("left_out(bottom, patch) if PARTS['made']", "[c for k in range(8) for c in left_out(bottom, k)] if PARTS['made']")]),
    (5, 'the target patch as one open area', [(NET, AREA + NET), (CELLS, "        if not home: cells = one_area(cells, goal)\n" + CELLS)]),
    (6, 'measured over the middles of the edges', [(SEARCH, "                to = (left[0] + right[0]) // 2, (left[1] + right[1]) // 2\n")]),
    (6, 'measured to where the straight line to the target meets the edge', [(NET, MEETS + NET), (SEARCH, "                to = meets(at, self.target, left, right)\n")]),
    (7, 'the way so far is the tight path up to the edge', [(NET, TIGHT + NET), (SEARCH, "                far, to = to_edge(pos, gates, left, right)\n"), (FAR, "")]),
    (8, 'the straight distance to the target counts 1.5 times', [(REST, REST.replace("far_off", "1.5 * far_off"))]),
    (8, 'only the straight distance to the target counts', [(REST, REST.replace("far + ", "")) ]),
    (11, 'cuts on a circle by one diagonal, mirrored: upper left to lower right', [UNORDERED, (TILT, TILT.replace("-1 if bottom else 1", "1"))]),
    (12, 'cuts on a circle by one diagonal, mirrored: lower left to upper right', [UNORDERED, (TILT, TILT.replace("-1 if bottom else 1", "-1"))]),
    (17, 'a near point is left out only if it is the last', [("way = list(itertools.dropwhile(lambda p: near(p, pos), way))", "way = [] if len(way) == 1 and near(way[0], pos) else way")]),
    (18, 'search again only when no point is left', [("if PARTS['research'] and not n.clear(", "if PARTS['research'] and not way and not n.clear(")]),
    (20, 'only points the worker steers for count as the last one', [(" else way, last\n", " else way, way[-1] if way else None\n")]),
    (22, 'let go when the line to the nearest point of the target is clear',
     [(LAST, LAST.replace("n.clear(pos, n.target)", "n.clear(pos, min((nearest(pos, a, b) for a, b in ring(n.goal)), key=lambda q: math.dist(pos, q)))"))]),
    (23, "the target's own corners count while walking too", [(LAST, LAST.replace("n.clear(", "n.sees("))]),
    (25, 'points too near each other go after smoothing, not before',
     [("        way = thin(way)\n        last =", "        last ="), ("        return [] if PARTS['own']", "        way = thin(way)\n        return [] if PARTS['own']")]),
    (29, 'on arrival the target at once when it is in sight',
     [("            if there: way = way[1:] ", "            if there: way = [] if len(way) == 2 and way[1] == last and n.clear(pos, n.target) else way[1:] ")]),
    (30, 'the speed may grow to 760, the step is cut back to 720', [("speed = max(40, min(720, (min(720,", "speed = max(40, min(760, (min(720,")]),
    (31, 'a step made too long by a push is always cut back, never halved', [("half=1", "half=2")]),
    (37, 'measured over the place on the edge with the shortest way over it to the target', [(NET, OVER + NET), (SEARCH, "                to = over(at, self.target, left, right)\n")]),
    (38, "P6's corners in the gap between P1 and P2 stay in the mesh", [("if PARTS['made'] and not home else ()", "if PARTS['made'] and not home and patch != 6 else ()")]),
    (39, 'smoothing takes out only points the worker itself sees past', [("            elif not gone: i += 1\n", "            elif not gone: break\n")]),
    (40, 'let go within 1226 fp of a footprint when the line ahead passes it by 795 fp',
     [("def follow(w):\n", NEAR_WALL + "def follow(w):\n"), (" and square(pos, way[0]) <= last_step\n", " and (square(pos, way[0]) <= last_step or near_wall(n, pos, way))\n")]),
    (41, "a corner point is pushed off the whole patch, one side after the other, as a worker is", [(NET, SIDES + NET), (OFF, WHOLE % 'brtl' + OFF)]),
    (42, 'the same, starting with the left side', [(NET, SIDES + NET), (OFF, WHOLE % 'lbrt' + OFF)]),
    (43, 'the way is measured over edges shortened by 1536 fp, the points stay at 1280',
     [(NET, OTHER + NET),
      (SEARCH, "                a, b = [q for q in self.cells[i] if q in self.cells[k]]\n                if math.dist(a, left) > math.dist(b, left): a, b = b, a\n"
               "                to = nearest(at, *other(a, b, (left, right), 1536))\n")]),
    (44, 'the way is measured over edge ends that are pushed off the footprints, as the points are',
     [(SEARCH, "                to = nearest(at, self.out.get(left, left), self.out.get(right, right))\n")]),
    (8, 'the straight distance to the target counts 0.75 times', [(REST, REST.replace("far_off", ".75 * far_off"))]),
    (43, 'the same, shortened by 1024 fp',
     [(NET, OTHER + NET),
      (SEARCH, "                a, b = [q for q in self.cells[i] if q in self.cells[k]]\n                if math.dist(a, left) > math.dist(b, left): a, b = b, a\n"
               "                to = nearest(at, *other(a, b, (left, right), 1024))\n")]),
    (45, 'the straight distance to the target counts at least 1536 fp', [(REST, REST.replace("far_off(to, self.target)", "max(1536, far_off(to, self.target))"))]),
    (46, 'the search closes edges, not triangles',
     [("gates, at, gone = heapq.heappop(heap)\n            if i in done: continue\n            done.add(i)\n",
       "gates, at, gone = heapq.heappop(heap)\n            came, i = i if isinstance(i, tuple) else (i, i)\n            if frozenset((came, i)) in done: continue\n            done.add(frozenset((came, i)))\n"),
      ("                if k in done: continue\n", "                if frozenset((i, k)) in done: continue\n"), ("next(count), k, gates +", "next(count), (i, k), gates +")]),
    (47, "the search ends as soon as it reaches the target's triangle", [(REST, REST.replace("(far +", "(-1 if k in self.goals else far +"))]),
    (48, "only the target's left side is shut by a middle that lies on it", [("for a, b in ring(shape))\n\n\ndef corner_point", "for a, b in ring(shape) if b[1] < a[1])\n\n\ndef corner_point")]),
    (49, 'corners on the side of a patch of the other kind are left out of the small patches, whatever the order',
     [("    earlier = MADE[bottom][:MADE[bottom].index('P%d' % patch)]\n", "    earlier = ['P0', 'P1', 'P2', 'P4'] if patch in (3, 5, 6, 7) else []\n")]),
    (51, "the search runs from the target back and ends as soon as it touches the worker's triangle",
     [("        heap = [(0, next(count), i, (), pos, 0) for i, c in enumerate(self.cells) if self.inside(c, pos)]\n",
       "        own, back = {i for i, c in enumerate(self.cells) if self.inside(c, pos)}, collections.defaultdict(list)\n"
       "        for i in list(self.next):\n            for k, left, right in self.next[i]: back[k].append((i, left, right))\n"
       "        heap = [(0, next(count), i, (), self.target, 0) for i in self.goals]\n"),
      ("            if i in self.goals:\n                found = funnel(", "            if i in own:\n                found = funnel("),
      ("            for k, left, right in self.next[i]:\n                if k in done", "            for k, left, right in back[i]:\n                if k in done"),
      (REST + " next(count), k, gates + ((left, right),), to, far))", "heapq.heappush(heap, (-1 if k in own else far + far_off(to, pos), next(count), k, ((left, right),) + gates, to, far))")]),
    (55, "a point is reached when its distance in whole fp is less than the last step's", [("last_step = square(pos, at[i - 1])", "last_step = length(pos[0] - at[i - 1][0], pos[1] - at[i - 1][1])"), ("square(pos, way[0]) <= last_step", "length(pos[0] - way[0][0], pos[1] - way[0][1]) < last_step")]),
    (4, 'going into the target by a side that stands against another footprint costs 1000 fp more',
     [("            right, left = self.end(a, b, False), self.end(b, a, True)\n",
       "            right, left = self.end(a, b, False), self.end(b, a, True)\n"
       "            if any(on(c, d, a) and on(c, d, b) for c, d in ring(self.goal)) and any(on(c, d, p) for k in self.closed for c, d in ring(SHAPES[k]) for p in (a, b)): self.dear.add((i, left, right))\n"),
      ("        self.known = {}\n\n", "        self.known = {}\n\n    dear = set()\n\n"), (FAR, "                far = gone + far_off(at, to) + 1000 * ((i, left, right) in self.dear)\n")]),
    (19, 'a new path is taken only when it puts another point before the old one', [(AGAIN, "and not n.same_way(pos, way) and n.aim(way) in n.route(pos, n.aim(way))[0][1:]:")]),
    (19, 'a new path is taken only when its first point is in sight', [(AGAIN, "and not n.same_way(pos, way) and n.clear(pos, n.aim(n.route(pos, n.aim(way))[0])):")]),
    (24, 'a line is clear only if it crosses every shortened edge on its way',
     [("    def clear(self, a, b):\n", GATES + "    def clear(self, a, b):\n        if not self.through(a, b): return False\n")]),
    (26, 'a footprint the worker stands close to, up to 1100 fp, does not block a line',
     [("blocks(a, b, w) for w in self.walls)", "blocks(a, b, w) for w in self.walls if min(math.dist(a, nearest(a, p, q)) for p, q in ring(w)) > 1100)")]),
    (56, 'the ends of the edges are shortened along the edge only, never pushed off the footprint', [(OFF, "    return p, p\n")]),
    (58, "a line counts only up to the target's edge, not to its centre",
     [("    def clear(self, a, b):\n", "    def clear(self, a, b):\n        if b == self.target and not self.home: b = at_edge(a, b)\n"), (NET, AT_EDGE + NET)]),
    (59, 'a point is let go of at a fixed 395 fp', [("square(pos, way[0]) <= last_step", "square(pos, way[0]) < 395 * 395")]),
    (60, 'corners of the target on the side of any patch are left out, not only of an earlier one',
     [("    earlier = MADE[bottom][:MADE[bottom].index('P%d' % patch)]\n", "    earlier = ['P%d' % k for k in range(8) if k != patch]\n")]),
    (61, "the ground's edge comes into the mesh before the footprints", [("enumerate(corners + line)", "enumerate(line + corners)")]),
    (61, "the ground's edge runs anticlockwise", [("[::1 if bottom else -1]", "[::-1 if bottom else 1]")]),
    (62, "the search ends in the left one of two triangles that hold the target's centre", [("max(self.goals, key=lambda i: sum(", "min(self.goals, key=lambda i: sum(")]),
    (65, 'the push goes right, top, left, bottom, each side with both its corners', [(PUSH, "    for side in ((x1, x1, y0, y1), (x0, x1, y1, y1), (x0, x0, y0, y1), (x0, x1, y0, y0)): p = pushed(p, side)\n")]),
    (65, 'the push goes top, left, bottom, right, the corner between right and top left to the right side',
     [(PUSH, "    if p[0] <= x1: p = pushed(p, (x0, x1, y1, y1))\n    for side in ((x0, x0, y0, y1), (x0, x1, y0, y0), (x1, x1, y0, y1)): p = pushed(p, side)\n")]),
    (67, 'a worker that stands before a side is pushed straight off it, only beside a corner one side after the other',
     [("x0 < p[0] < x1 and y0 < p[1] < y1: return pushed(p, box)", "x0 <= p[0] <= x1 or y0 <= p[1] <= y1: return pushed(p, box)")]),
    (67, 'the same before the lower and the upper side only', [("x0 < p[0] < x1 and y0 < p[1] < y1: return pushed(p, box)", "x0 <= p[0] <= x1: return pushed(p, box)")]),
    (68, 'a point is let go of only when it is nearer than the last step was long', [("square(pos, way[0]) <= last_step", "square(pos, way[0]) < last_step")]),
    (69, 'the last point is let go of at 1024 fp too', [("way[0][1] - pos[1]) < PARTS['near']:", "way[0][1] - pos[1]) <= PARTS['near']:")]),
    (70, 'the distance to the last point is judged from where the step ended before the push', [
        ("length(way[0][0] - pos[0], way[0][1] - pos[1]) < PARTS['near']:",
         "length(*(lambda s: (way[0][0] - s[0], way[0][1] - s[1]))(before_the_push(w, i, aims) if i else pos)) < PARTS['near']:"),
        ("\n\ndef rounded_length(v):",
         "\n\ndef before_the_push(w, i, aims):\n"
         "    p, q = w.at[i - 1], w.at[i]\n"
         "    v = (p[0] - w.at[i - 2][0], p[1] - w.at[i - 2][1]) if i > 1 else (0, 0)\n"
         "    x, y = aims[i - 1]\n"
         "    to = x - p[0], (MIRROR - y if w.bottom else y) - p[1]\n"
         "    for op in (1, -1):\n"
         "        s = step(v, to, op)\n"
         "        own = p[0] + s[0], p[1] + s[1]\n"
         "        if own != q and kept_off_all(own, pushing(w)) == q: return (own[0], MIRROR - own[1]) if w.bottom else own\n"
         "    return (q[0], MIRROR - q[1]) if w.bottom else q\n"
         "\n\ndef rounded_length(v):")]),
    (72, 'nearer than 1024 fp as SC2 squares in 20.12: (dx*dx >> 12) + (dy*dy >> 12) < 256, for the last point only',
     [("and length(way[0][0] - pos[0], way[0][1] - pos[1]) < PARTS['near']:", "and ((way[0][0] - pos[0]) ** 2 >> 12) + ((way[0][1] - pos[1]) ** 2 >> 12) < 256:")]),
    (72, 'the same, also for the points left out when a path is built',
     [("and length(way[0][0] - pos[0], way[0][1] - pos[1]) < PARTS['near']:", "and ((way[0][0] - pos[0]) ** 2 >> 12) + ((way[0][1] - pos[1]) ** 2 >> 12) < 256:"),
      ("near = lambda p, q: length(p[0] - q[0], p[1] - q[1]) < PARTS['near']", "near = lambda p, q: ((p[0] - q[0]) ** 2 >> 12) + ((p[1] - q[1]) ** 2 >> 12) < 256")]),
    (71, 'the same, and the test comes before the search again', [
        ("            if PARTS['research'] and not n.clear(pos, n.aim(way)) and not n.same_way(pos, way): way, last = n.route(pos, n.aim(way))\n",
         "            seen = before_the_push(w, i, aims)\n"
         "            if not there and way and way[0] == last and n.aim(way) != n.target and length(way[0][0] - seen[0], way[0][1] - seen[1]) < PARTS['near']:\n"
         "                way, last = n.route(pos)\n"
         "            elif PARTS['research'] and not n.clear(pos, n.aim(way)) and not n.same_way(pos, way): way, last = n.route(pos, n.aim(way))\n"),
        ("\n\ndef rounded_length(v):",
         "\n\ndef before_the_push(w, i, aims):\n"
         "    p, q = w.at[i - 1], w.at[i]\n"
         "    v = (p[0] - w.at[i - 2][0], p[1] - w.at[i - 2][1]) if i > 1 else (0, 0)\n"
         "    x, y = aims[i - 1]\n"
         "    to = x - p[0], (MIRROR - y if w.bottom else y) - p[1]\n"
         "    for op in (1, -1):\n"
         "        s = step(v, to, op)\n"
         "        own = p[0] + s[0], p[1] + s[1]\n"
         "        if own != q and kept_off_all(own, pushing(w)) == q: return (own[0], MIRROR - own[1]) if w.bottom else own\n"
         "    return (q[0], MIRROR - q[1]) if w.bottom else q\n"
         "\n\ndef rounded_length(v):")])]

# rows without code, and why
NO_CODE = {73: 'built on the walking mesh of 2026-12-23, which the path finder replaced (#916); counted with a live enemy only; the code is ccf8ef87',
           2: 'a special case for one patch, not allowed whatever its numbers', 9: 'a second search; measured by hand, 2026-12-27',
           10: 'counted with a live enemy only; the frame drawn by hand is gone, the edge of the ground comes from the pathing grid', 13: 'right since chunk I, with geysers and corners; the part "order" of compare-walks.py --parts',
           14: 'one cut turned by hand; the cuts are held in path-finder-facts.py', 15: '673 cuts turned one by one, counted with a live enemy only; the cuts SC2 has are held in path-finder-facts.py',
           16: 'a way of working, not a rule', 21: 'in the script it changes no walk (tried 2026-12-28): the path is still bent on the loops of the let go',
           27: 'read off from loops of the let go, counted with a live enemy only; "let go" in path-finder-facts.py has the clean ones',
           32: 'counted with a live enemy only; "too long" in path-finder-facts.py: the middle between start and pushed end gives every halved step to the fp',
           33: '56 measures, counted with a live enemy only; the clean one, by the distance of the start from the corner, is "too long" in path-finder-facts.py', 34: 'the same value, so nothing to run',
           35: 'read off from four tipping points; TURNS in path-finder-facts.py holds them', 36: '44 points of the footprint for each of four targets',
           50: '31 ways of rounding a mean, in all orders of the corners; none parts x = 125 and 126 (open) from 130 (shut)',
           52: 'a screen of 105 measures on whole lengths, screen.py in the work notes; none explains the choices',
           53: 'a search for two mesh points on the line, gates.py in the work notes; there are none',
           54: 'a screen of lengths and clearances to shared mesh points, shared.py in the work notes; no natural one fits',
           57: 'gives (1276, -106) at P0, where only (1280, 0) fits', 63: 'changes no walk, whichever triangle it is (tried 2026-12-29)',
           64: 'a special case for one patch, as row 2 (tried 2026-12-29)', 66: 'changes no walk (tried 2026-12-29): no worker in them is pushed from deep enough; ClearancePushTest holds the search'}


def changed(source, path, edits, name):
    """path-finder.py with an idea in it."""
    for old, new in edits:
        if source.count(old) != 1: raise SystemExit('path-finder-ideas.py: "%s" does not fit the script any more, write it anew: %r stands there %d times' % (name, old[:70], source.count(old)))
        source = source.replace(old, new)
    m = types.ModuleType('path_finder_idea')
    m.__file__ = path
    exec(compile(source, path, 'exec'), m.__dict__)
    return m


def state(path):
    """Of the script and of the list of recordings it reads."""
    said = hashlib.sha256()
    for p in (path, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'path-finder-recordings.txt')):
        with open(p, 'rb') as f: said.update(f.read())
    return said.hexdigest()[:16]


def table_rows(doc):
    """The numbers of the rows of "What does not work"."""
    with open(doc) as f: text = f.read()
    text = text[text.index('## What does not work: every failed idea'):]
    return {int(n) for n in re.findall(r'^\| (\d+) \|', text[:text.index('\n## ', 10)], re.M)}


def check(path, doc, pins):
    """Is the list complete, and does it belong to the script of today?"""
    wrong, rows, here = [], table_rows(doc), {i[0] for i in IDEAS} | set(NO_CODE)
    for n in sorted(rows - here): wrong.append('row %d of "What does not work" is not in path-finder-ideas.py: add it to IDEAS, or to NO_CODE with the reason' % n)
    for n in sorted(here - rows): wrong.append('row %d of path-finder-ideas.py is not in "What does not work"' % n)
    if len(rows) < 30: wrong.append('the table "What does not work" was not found')
    first = open(pins).readline() if os.path.exists(pins) else ''
    if state(path) not in first: wrong.append('the failed ideas were counted with another state of path-finder.py or of path-finder-recordings.txt: run compare-walks.py --ideas')
    return wrong, 'ideas: %d rows of "What does not work", %d ideas as code, %d rows without' % (len(rows), len(IDEAS), len(NO_CODE))
