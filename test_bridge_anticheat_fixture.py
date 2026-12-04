import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

FIXTURE = Path(__file__).resolve().with_name('bridge_anticheat_fixture.py')


class FixtureTests(unittest.TestCase):
    def run_fixture(self, command, path):
        return subprocess.run([sys.executable, str(FIXTURE), command, str(path)],
                              text=True, capture_output=True, check=False)

    def test_generate_and_protect_existing_file(self):
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / 'cases.ndjson'
            result = self.run_fixture('generate', output)
            self.assertEqual(result.returncode, 0, result.stderr)
            original = output.read_bytes()
            rows = [json.loads(line) for line in original.splitlines()]
            self.assertEqual([row['case'] for row in rows], ['manual_line', 'manual_pause', 'detached_line'])
            self.assertTrue(all(row['schema'] == 'star.bridge-fixture.v1' and len(row['events']) == 4 and 'decision' not in row for row in rows))
            self.assertEqual(self.run_fixture('generate', output).returncode, 2)
            self.assertEqual(output.read_bytes(), original)

    def test_report_exit_codes(self):
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / 'decisions.ndjson'
            expected = self.run_fixture('expected', output)
            self.assertEqual(expected.returncode, 0, expected.stderr)
            accepted = self.run_fixture('check', output)
            self.assertEqual(accepted.returncode, 0, accepted.stderr)
            self.assertIn('3 expected cases, 0 errors', accepted.stdout)
            rows = [json.loads(line) for line in output.read_text(encoding='utf-8').splitlines()]
            rows[2]['decision'] = 'allow'
            output.write_text('\n'.join(map(json.dumps, rows)), encoding='utf-8')
            rejected = self.run_fixture('check', output)
            self.assertEqual(rejected.returncode, 1)
            self.assertIn('FAIL detached_line', rejected.stdout)
            output.write_text(json.dumps(rows[0]) + '\n' + json.dumps(rows[0]), encoding='utf-8')
            repeated = self.run_fixture('check', output)
            self.assertEqual(repeated.returncode, 2)
            self.assertIn('duplicate case', repeated.stderr)


if __name__ == '__main__':
    unittest.main(verbosity=2)
