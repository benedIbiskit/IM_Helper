"""Compare two JaCoCo reports generated together from the same debug build."""

from pathlib import Path
from xml.etree import ElementTree


ROOT = Path(__file__).resolve().parents[1] / "app/build/reports/coverage"


def read_lines(path):
    root = ElementTree.parse(path).getroot()
    lines = {
        (package.attrib["name"], source.attrib["name"], line.attrib["nr"]):
        int(line.attrib["ci"]) > 0
        for package in root.findall("package")
        for source in package.findall("sourcefile")
        for line in source.findall("line")
    }
    if not lines:
        raise ValueError(f"No source lines in {path}")
    return lines


def main():
    jvm = read_lines(ROOT / "test/debug/report.xml")
    android = read_lines(ROOT / "androidTest/debug/connected/report.xml")
    if jvm.keys() != android.keys():
        raise SystemExit("Different source lines. Regenerate both reports from one revision.")
    total = len(jvm)
    combined = sum(jvm[key] or android[key] for key in jvm)
    for label, count in (("JVM", sum(jvm.values())), ("Android", sum(android.values())),
                         ("Combined", combined)):
        print(f"{label}: {count}/{total} ({count / total:.2%})")


if __name__ == "__main__":
    main()
