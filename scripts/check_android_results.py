"""Reject incomplete connected Android test runs, including assumption skips."""

from pathlib import Path
from xml.etree import ElementTree


RESULTS = Path(__file__).resolve().parents[1] / "app/build/outputs/androidTest-results/connected/debug"


def check_results(directory):
    reports = list(directory.glob("TEST-*.xml"))
    if len(reports) != 1:
        raise ValueError(f"Expected one emulator report, found {len(reports)}")
    root = ElementTree.parse(reports[0]).getroot()
    cases = root.findall(".//testcase")
    if not cases or len(cases) != int(root.attrib["tests"]):
        raise ValueError("Missing or incomplete Android test cases")
    for suite in [root, *root.iterfind(".//testsuite")]:
        for field in ("failures", "errors", "skipped"):
            if int(suite.get(field, "0")):
                raise ValueError(f"Android tests: {field}={suite.get(field)}")
    for case in cases:
        if any(case.find(tag) is not None for tag in ("failure", "error", "skipped")):
            raise ValueError(f"Android test did not pass: {case.get('name')}")
    return len(cases)


if __name__ == "__main__":
    print(f"Android tests passed: {check_results(RESULTS)} (0 skipped)")
