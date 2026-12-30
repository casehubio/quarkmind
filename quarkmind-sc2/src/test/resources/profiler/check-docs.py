"""Do the documents about SC2's physics still point at things that exist? (#928)
  python3 check-docs.py          every reference that leads nowhere, exit code 1 when there is one
It knows nothing about whether a sentence is true: that a rule holds is the matter of the tests a document names. It holds: classes, tests and their methods, classes and their
members, files, settings, commits, sections, passages named as §N "Title" (of the physics document) or `docs/x.md` "Title", in comments of the code too, and that every failed idea of decision-facts.py and step-ideas.py is named in a table row of these documents that has its count, as the table of mean walks has those of decision-facts.py
(the failed ideas of path-finder-ideas.py are held by compare-walks.py --check). A number anywhere else in a sentence is not looked at. Something that is not ours, or is named because it is gone, stands in OUTSIDE."""
import importlib.util, os, re, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '../../../../..'))
PHYSICS = 'docs/sc2-physics-constants.md'
DOCS = [PHYSICS, 'docs/sc2-path-finder.md', 'docs/sc2-dead-ends.md', 'docs/sc2-worker-ladder.md', 'docs/calibration-catalogue.md', 'docs/guides/emulator-calibration-process.md', 'docs/guides/test-catalog.md',
        'docs/sc2-mesh-question.md', 'CLAUDE.md']
OUTSIDE = {'sc2_pathing/sim/navmesh.py', 'docs/protocol.md', 'DetourPathCorridor.cpp', 'TorchesAIE_v4.SC2Map', 'ExecuteInfo.txt',
           '../parent/docs/INDEX.md', '../parent/docs/brief/PLATFORM-BRIEF.md'}
OUTSIDE |= {'FootprintData.xml', 'UnitData.xml', 'void.xml', 'liberty.xml', 'LateralAcceleration', 'TurningRate', 'InnerRadius', 'SeparationRadius', 'ChronoBoostEnergyCost', 'SquareRoot',
            'RandomInt', 'GameSetSeed', 'MeleeInitAI'}   # SC2's data and script functions, and OpenBW's
OUTSIDE |= {a + b for a in ('', 'Hash', 'LinkedHash', 'Tree', 'Enum', 'IdentityHash', 'Array') for b in ('Map', 'Set', 'List')}
JDK = ('IdentityHashMap.', 'System.', 'TreeMap.', 'HashMap.', 'Math.', 'StrictMath.')
BASELINES = {'rules', 'rules, bottom base', 'rules, top base', 'nothing acceptable: rules', 'its turn: rules', 'its turn: the same without that',
             'step: the rule', 'brakes: the rule'}  # what the ideas are compared with


def text_of(path): return open(os.path.join(ROOT, path), encoding='utf-8').read()


def git(*words, given=None): return subprocess.run(["git", "-C", ROOT, *words], input=given, capture_output=True, text=True, check=True).stdout


def tree():
    """{file name: [paths]} of the repo, new files too."""
    names = {}
    for p in git("ls-files", "-co", "--exclude-standard").split("\n"):
        if p and os.path.exists(os.path.join(ROOT, p)): names.setdefault(os.path.basename(p), []).append(p)
    return names


def java(names):
    """{class: text of its file}, nested classes too."""
    classes = {}
    for f, paths in names.items():
        if not f.endswith('.java'): continue
        text = '\n'.join(text_of(p) for p in paths)
        classes[f[:-5]] = text
        for inner in re.findall(r'\b(?:class|record|interface|enum)\s+([A-Z]\w+)', text): classes.setdefault(inner, text)
    return classes


def plain(title): return re.sub(r'[`*]', '', title).strip(' .:').lower()


def passages(text):
    """Titles somebody can be sent to: headings, and what a paragraph, list entry or table row begins with in bold or italics."""
    titles = [m.group(1) for m in re.finditer(r'^#{2,6} (.*)$', text, re.M)]
    return [plain(t) for t in titles + [m.group(2) for m in re.finditer(r'^(?:[-|] |\d+\. )?(\*{1,2})(.+?)\1', text, re.M)]]


def missing_commits(shas):
    """Those git does not know. A clone without its history knows nothing, so it is not asked."""
    if git("rev-parse", "--is-shallow-repository").strip() != "false":
        print('NOT CHECKED: %d commits, this clone has no history' % len(shas))
        return set()
    answers = git("cat-file", "--batch-check", given="".join(s + "^{commit}\n" for s in shas)).split("\n")
    return {s for s, a in zip(shas, answers) if a.endswith(("missing", "ambiguous"))}


def in_numbers(row): return set(re.findall(r'(?<![\d.])\d+(?:\.\d+)?(?![\d]|\.\d)', row))


def failed_ideas():
    """[(script, idea, its counts)], and the mean walks: {workers: numbers its row has}"""
    def script(name):
        spec = importlib.util.spec_from_file_location(name.replace('-', '_'), os.path.join(HERE, name + '.py'))
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        return module
    decisions, steps = script('decision-facts'), script('step-ideas')
    ideas = [('decision-facts.py', i, [wrong]) for i, (_, _, wrong) in decisions.IDEAS.items()] + \
            [('step-ideas.py', i, [n for n in c if n] if isinstance(c, tuple) else [c]) for i, c in steps.COUNTS.items()]
    walks = {}
    for (workers, _), way in decisions.MEAN_WALK.items(): walks.setdefault(workers, []).append('%.3fu' % way)
    return [i for i in ideas if i[1] not in BASELINES], walks


def leads_nowhere(q, names, classes, settings):
    """What is wrong with one word in backticks, or None."""
    if q in OUTSIDE or q.startswith(JDK): return None
    a_file = re.fullmatch(r'[\w./-]+\.(java|py|md|json|txt|tsv|gz|properties|drl|xml|yaml|yml|csv|onnx)', q)
    if a_file:
        base = q.split('/')[-1]
        return None if base in names and ('/' not in q or any(p.endswith(q.lstrip('./')) for p in names[base])) else 'no file'
    m = re.fullmatch(r'([A-Z]\w*(?:Test|IT))(?:[#.](\w+))?(?:\(\))?', q) or re.fullmatch(r'([A-Z]\w*[a-z]\w*)[#.](\w+)(?:\(\))?', q)
    if m:
        if m.group(1) not in classes: return 'no class'
        return 'no member' if m.group(2) and not re.search(r'\b%s\b' % m.group(2), classes[m.group(1)]) else None
    if re.fullmatch(r'(starcraft|quarkmind)(\.[a-z0-9-]+){2,}', q): return None if re.search(re.escape(q) + r'(?![\w.-])', settings) else 'no setting'
    if re.fullmatch(r'(?:[A-Z][a-z0-9]+){2,}', q) and q not in classes: return 'no class'
    return None


def main():
    names, wrong = tree(), []
    classes = java(names)
    settings = '\n'.join([text_of(p) for p in names.get('application.properties', [])] + [t for t in classes.values() if 'starcraft.' in t or 'quarkmind.' in t])
    parts = re.split(r'^## (\d+[a-z]?)\. ', text_of(PHYSICS), flags=re.M)
    sections = {n: passages('## ' + text) for n, text in zip(parts[1::2], parts[2::2])}
    rows, commits, titles = [], {}, {p: passages(text_of(p)) for f, ps in names.items() if f.startswith('sc2-') and f.endswith('.md') for p in ps}

    def pointers(where, line):
        for s in re.findall(r'§(\d+[a-z]?)', line):
            if s not in sections: wrong.append('%s no section §%s' % (where, s))
        for s, title in re.findall(r'§(\d+[a-z]?) (?:\\?"|\(")([^"\\]+)\\?"', line):
            if s in sections and not any(plain(title) in t for t in sections[s]): wrong.append('%s no passage §%s "%s"' % (where, s, title))
        for path, title in re.findall(r'(docs/[\w/-]+\.md)`? "([^"]+)"', line):
            if path in titles and not any(plain(title) in t for t in titles[path]): wrong.append('%s no passage "%s" in %s' % (where, title, path))

    for f, ps in names.items():
        if f.endswith(('.java', '.py')) and f != os.path.basename(__file__):
            for p in ps:
                if 'quarkmind-sc2/' in p and '§' in text_of(p):
                    for n, line in enumerate(text_of(p).split('\n'), 1):
                        if re.search(r'physics[ -](doc|constants)', line, re.I): pointers('%s:%d' % (p, n), line)
    for doc in DOCS:
        fence = False
        for n, line in enumerate(text_of(doc).split('\n'), 1):
            if line.startswith('```'): fence = not fence
            if fence: continue
            if line.startswith('|'): rows.append(line)
            for q in re.findall(r'`([^`\s]+)`', line) + re.findall(r'`(?:python3 )?([\w./-]+\.(?:py|sh)) [^`]*`', line):
                what = leads_nowhere(q, names, classes, settings)
                if what: wrong.append('%s:%d %s %s' % (doc, n, what, q))
                if re.fullmatch(r"[0-9a-f]{8,12}", q) and re.search("[a-f]", q): commits.setdefault(q, []).append("%s:%d" % (doc, n))
            pointers('%s:%d' % (doc, n), line)
    for sha in sorted(missing_commits(sorted(commits))): wrong.append("%s no commit %s" % (commits[sha][0], sha))
    ideas, walks = failed_ideas()
    for script, idea, counts in ideas:
        mine = [r for r in rows if '`%s`' % idea in r]
        if not mine: wrong.append('%s: no table row names the failed idea "%s"' % (script, idea))
        elif not any({str(n) for n in counts} <= in_numbers(r) for r in mine): wrong.append('%s: no row of the failed idea "%s" has its count %s' % (script, idea, counts))
    for workers, ways in walks.items():
        if not any(re.match(r'\| [\d.]+ \| %d \|' % workers, r) and all(w in r for w in ways) for r in rows): wrong.append('%s: no row of mean walks with %d workers has %s' % (PHYSICS, workers, ways))
    for w in wrong: print(w)
    print('%d references lead nowhere' % len(wrong))
    return bool(wrong)


if __name__ == '__main__': sys.exit(main())
