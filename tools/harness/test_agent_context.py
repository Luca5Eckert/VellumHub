"""Check the deliberately narrow agent-context contract (standard library only)."""
import re
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HEADING = "## Agent skills (load only what the task needs)"
ROUTE = re.compile(r"- [^:\n<>]+: (\.agents/skills/[a-z0-9]+(?:-[a-z0-9]+)*/SKILL\.md)")
FENCE = re.compile(r"^ {0,3}(\x60{3,}|~{3,})(.*)$")


def visible_lines(markdown: str):
    """Ignore HTML comments and fenced examples, not a general Markdown parser."""
    in_comment = False
    fence = None
    for line in markdown.splitlines():
        marker = FENCE.match(line)
        if fence:
            if (marker and marker[1][0] == fence[0]
                    and len(marker[1]) >= len(fence) and not marker[2].strip()):
                fence = None
            continue
        if in_comment or "<!--" in line:
            rest = line
            while True:
                token = "-->" if in_comment else "<!--"
                pos = rest.find(token)
                if pos < 0:
                    break
                in_comment = not in_comment
                rest = rest[pos + len(token):]
            continue
        if marker:
            fence = marker[1]
            continue
        yield line


def skill_routes(markdown: str) -> tuple[list[str], list[str]]:
    lines = list(visible_lines(markdown))
    headings = [i for i, line in enumerate(lines) if line == HEADING]
    if len(headings) != 1:
        return [], ["Expected exactly one agent skills heading"]
    routes, errors = [], []
    for line in lines[headings[0] + 1:]:
        if re.match(r"^ {0,3}#{1,2}(?:\s|$)", line):
            break
        if line.startswith("- "):
            match = ROUTE.fullmatch(line)
            if match:
                routes.append(match[1])
            else:
                errors.append(f"Invalid skill route entry: {line}")
    if not routes:
        errors.append("AGENTS.md contains no skill routes")
    if len(routes) != len(set(routes)):
        errors.append("Duplicate skill route in AGENTS.md")
    return routes, errors


def check_metadata(content: str, expected: str) -> list[str]:
    # Repository convention: exactly two top-level, single-line plain strings.
    # Reject other YAML syntax rather than silently misinterpret it.
    lines = content.splitlines()
    if not lines or lines[0] != "---" or "---" not in lines[1:]:
        return ["Missing frontmatter"]
    end = lines.index("---", 1)
    values = {}
    errors = []
    for line in lines[1:end]:
        match = re.fullmatch(r"(name|description):[ \t]+(.+)", line)
        if not match:
            errors.append("Expected name/description with a single-line plain string")
            continue
        key, value = match[1], match[2].strip()
        if key in values:
            errors.append(f"Duplicate metadata key: {key}")
        values[key] = value
    if values.get("name") != expected:
        errors.append("Skill name must match directory")
    description = values.get("description", "")
    if (not description or not description[0].isalpha()
            or description.casefold() in {"null", "true", "false", "yes", "no", "on", "off", "y", "n"}
            or re.search(r":(?:\s|$)|\s#", description)):
        errors.append("Skill requires one nonempty plain-text description")
    return errors


def check(root: Path) -> list[str]:
    entry = root / "AGENTS.md"
    if not entry.is_file():
        return ["Missing AGENTS.md"]
    routes, errors = skill_routes(entry.read_text(encoding="utf-8"))
    discovered = {p.relative_to(root).as_posix()
                  for p in (root / ".agents/skills").glob("*/SKILL.md") if p.is_file()}
    for route in sorted(set(routes) - discovered):
        errors.append(f"Invalid or missing skill route: {route}")
    for route in sorted(discovered - set(routes)):
        errors.append(f"Skill not discoverable via AGENTS.md: {route}")
    for route in sorted(discovered):
        content = (root / route).read_text(encoding="utf-8")
        errors.extend(f"{error}: {route}" for error in check_metadata(content, Path(route).parent.name))
    return errors


class AgentContextTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.entry = self.root / "AGENTS.md"
        self.route = ".agents/skills/example/SKILL.md"
        self.skill = self.root / self.route
        self.skill.parent.mkdir(parents=True)
        self.write_router(f"- Example: {self.route}")
        self.write_metadata("name: example\ndescription: Example skill")

    def write_router(self, body):
        self.entry.write_text(f"{HEADING}\n{body}\n", encoding="utf-8")

    def write_metadata(self, body):
        self.skill.write_text(f"---\n{body}\n---\n", encoding="utf-8")

    def test_repository_context(self):
        self.assertEqual([], check(ROOT))

    def test_valid_fixture(self):
        self.assertEqual([], check(self.root))

    def test_missing_entry(self):
        self.entry.unlink()
        self.assertIn("Missing AGENTS.md", check(self.root))

    def test_missing_skill(self):
        self.skill.unlink()
        self.assertTrue(any("missing skill route" in e for e in check(self.root)))

    def test_unlisted_skill(self):
        self.write_router("No routes.")
        self.assertTrue(any("not discoverable" in e for e in check(self.root)))

    def test_duplicate_route(self):
        self.write_router(f"- Example: {self.route}\n- Again: {self.route}")
        self.assertIn("Duplicate skill route in AGENTS.md", check(self.root))

    def test_non_routes_do_not_count(self):
        examples = [
            f"<!-- - Example: {self.route} -->",
            f"<!--\n- Example: {self.route}\n-->",
            f"~~~markdown\n- Example: {self.route}\n~~~",
            f"Example path: {self.route}",
            f"## Other section\n- Example: {self.route}",
        ]
        for body in examples:
            with self.subTest(body=body):
                self.write_router(body)
                self.assertTrue(any("not discoverable" in e for e in check(self.root)))

    def test_hidden_heading_does_not_count(self):
        for body in [f"<!--\n{HEADING}\n- Example: {self.route}\n-->",
                     f"~~~markdown\n{HEADING}\n- Example: {self.route}\n~~~"]:
            with self.subTest(body=body):
                self.entry.write_text(body, encoding="utf-8")
                self.assertIn("Expected exactly one agent skills heading", check(self.root))

    def test_duplicate_heading(self):
        self.write_router(f"- Example: {self.route}\n{HEADING}")
        self.assertIn("Expected exactly one agent skills heading", check(self.root))

    def test_invalid_route_entry(self):
        self.write_router("- Example: .agents/skills/../SKILL.md")
        self.assertTrue(any("Invalid skill route entry" in e for e in check(self.root)))

    def test_mismatched_name(self):
        self.write_metadata("name: wrong\ndescription: Example")
        self.assertTrue(any("name must match" in e for e in check(self.root)))

    def test_invalid_description(self):
        for value in ["", "   ", "# comment", ">-", "|", "null", "false", "[]", '""', "Example: invalid"]:
            with self.subTest(value=value):
                self.write_metadata(f"name: example\ndescription: {value}")
                self.assertTrue(any("description" in e for e in check(self.root)))

    def test_duplicate_metadata(self):
        for body in ["name: example\nname: example\ndescription: Example",
                     "name: example\ndescription: Example\ndescription: Other",
                     "name: example\ndescription: Example\ndescription:"]:
            with self.subTest(body=body):
                self.write_metadata(body)
                self.assertTrue(check(self.root))

    def test_malformed_frontmatter(self):
        for content in ["# No metadata", "---\nname: example\ndescription: Example",
                        "---\nname: example\ndescription: Example\n  unexpected: value\n---"]:
            with self.subTest(content=content):
                self.skill.write_text(content, encoding="utf-8")
                self.assertTrue(check(self.root))


if __name__ == "__main__":
    unittest.main()
