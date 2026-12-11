"""Executable contract for the root agent skill router (standard library only)."""
import re
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ROUTE = re.compile(r"(?<![\w/])\.?agents/skills/[^\s`]+/SKILL\.md")
SKILL = re.compile(r"\.agents/skills/([a-z0-9]+(?:-[a-z0-9]+)*)/SKILL\.md")


def check(root: Path) -> list[str]:
    errors = []
    entry = root / "AGENTS.md"
    if not entry.is_file():
        return ["Missing AGENTS.md"]
    routes = ROUTE.findall(entry.read_text(encoding="utf-8"))
    discovered = {p.relative_to(root).as_posix()
                  for p in (root / ".agents/skills").glob("*/SKILL.md") if p.is_file()}
    if not routes:
        errors.append("AGENTS.md contains no skill routes")
    if len(routes) != len(set(routes)):
        errors.append("Duplicate skill route in AGENTS.md")
    for route in sorted(set(routes)):
        if not SKILL.fullmatch(route) or route not in discovered:
            errors.append(f"Invalid or missing skill route: {route}")
    for route in sorted(discovered - set(routes)):
        errors.append(f"Skill not discoverable via AGENTS.md: {route}")
    for route in sorted(discovered):
        content = (root / route).read_text(encoding="utf-8")
        frontmatter = re.match(r"\A---\r?\n(.*?)\r?\n---(?:\r?\n|$)", content, re.S)
        if not frontmatter:
            errors.append(f"Missing frontmatter: {route}")
            continue
        meta = frontmatter.group(1)
        names = re.findall(r"^name:\s*([^\r\n]+)$", meta, re.M)
        descriptions = re.findall(r"^description:[ \t]*(\S[^\r\n]*)$", meta, re.M)
        expected = Path(route).parent.name
        if names != [expected]:
            errors.append(f"Skill name must match directory: {route}")
        if len(descriptions) != 1:
            errors.append(f"Skill requires one nonempty description: {route}")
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
        self.entry.write_text(f"- Example: {self.route}\n", encoding="utf-8")
        self.skill.write_text("---\nname: example\ndescription: Example skill\n---\n", encoding="utf-8")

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
        self.entry.write_text("No routes.\n", encoding="utf-8")
        self.assertTrue(any("not discoverable" in e for e in check(self.root)))

    def test_duplicate_route(self):
        self.entry.write_text(f"{self.route}\n{self.route}\n", encoding="utf-8")
        self.assertIn("Duplicate skill route in AGENTS.md", check(self.root))

    def test_mismatched_name(self):
        self.skill.write_text("---\nname: wrong\ndescription: Example\n---\n", encoding="utf-8")
        self.assertTrue(any("name must match" in e for e in check(self.root)))

    def test_missing_description(self):
        self.skill.write_text("---\nname: example\ndescription:\n---\n", encoding="utf-8")
        self.assertTrue(any("nonempty description" in e for e in check(self.root)))


if __name__ == "__main__":
    unittest.main()
