import unittest
from pathlib import Path
from tempfile import TemporaryDirectory

from check_android_results import check_results


class AndroidReportTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.directory = Path(temp.name)
        self.file = self.directory / "TEST-emulator.xml"

    def test_requires_single_report(self):
        with self.assertRaises(ValueError):
            check_results(self.directory)
        self.file.touch()
        (self.directory / "TEST-other.xml").touch()
        with self.assertRaises(ValueError):
            check_results(self.directory)

    def test_counts_cases_in_multiple_suites(self):
        self.file.write_text(
            '<testsuites tests="2"><testsuite><testcase/></testsuite>'
            '<testsuite><testcase/></testsuite></testsuites>'
        )
        self.assertEqual(2, check_results(self.directory))

    def test_rejects_empty_partial_and_unsuccessful_runs(self):
        for xml in (
            '<testsuites tests="0"/>',
            '<testsuite tests="2"><testcase/></testsuite>',
            '<testsuite tests="1" skipped="1"><testcase/></testsuite>',
            '<testsuite tests="1"><testcase><skipped/></testcase></testsuite>',
            '<testsuite tests="1"><testcase><failure/></testcase></testsuite>',
            '<testsuite tests="1"><testcase><error/></testcase></testsuite>',
        ):
            with self.subTest(xml=xml), self.assertRaises(ValueError):
                self.file.write_text(xml)
                check_results(self.directory)
