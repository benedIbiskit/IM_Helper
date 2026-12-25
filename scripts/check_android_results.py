"""Validate both Gradle test suites, including assumption skips."""

from pathlib import Path
from xml.etree import ElementTree


BUILD = Path(__file__).resolve().parents[1] / "app/build"
RESULTS = BUILD / "outputs/androidTest-results/connected/debug"
JVM_RESULTS = BUILD / "test-results/testDebugUnitTest"


def check_results(directory):
    reports = list(directory.glob("TEST-*.xml"))
    if len(reports) != 1:
        raise ValueError(f"Expected one emulator report, found {len(reports)}")
    return check_report(reports[0])


def check_report(report):
    root = ElementTree.parse(report).getroot()
    cases = root.findall(".//testcase")
    if not cases or len(cases) != int(root.attrib["tests"]):
        raise ValueError(f"Missing or incomplete test cases in {report.name}")
    for suite in [root, *root.iterfind(".//testsuite")]:
        for field in ("failures", "errors", "skipped"):
            if int(suite.get(field, "0")):
                raise ValueError(f"{report.name}: {field}={suite.get(field)}")
    for case in cases:
        if any(case.find(tag) is not None for tag in ("failure", "error", "skipped")):
            raise ValueError(f"Test did not pass: {case.get('name')}")
    return len(cases)


def check_suites(jvm_directory, android_directory):
    jvm = sum(check_report(path) for path in jvm_directory.glob("TEST-*.xml"))
    android = check_results(android_directory)
    # Keep the existing suite as a floor while allowing new tests.
    if jvm < 47 or android < 14:
        raise ValueError(f"Expected at least 47 JVM and 14 Android tests, got {jvm} and {android}")
    return jvm, android


if __name__ == "__main__":
    jvm, android = check_suites(JVM_RESULTS, RESULTS)
    print(f"Tests passed: {jvm + android} ({jvm} JVM, {android} Android, 0 skipped)")
