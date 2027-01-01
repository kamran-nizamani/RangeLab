import unittest
import sys
import csv
import io
import subprocess
import tempfile
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from analyze import summarize

class AnalysisCheck(unittest.TestCase):
    def test_no_fabricated_data(self):
        a,b=summarize([])
        self.assertFalse(a);self.assertFalse(b)
    def test_optional_marker(self):
        _,b=summarize([dict(device_label="Sensor",distance_m="",session="A",type="ble_sample",requested_phy="None",tx_phy="Unknown",rx_phy="Unknown",rssi_dbm="-68",status="0")])
        self.assertEqual(b[("Sensor",-1,"None","Unknown","Unknown")]["values"],[-68])
    def test_results(self):
        common=dict(device_label='My test',distance_m='20',position='Table',session='A')
        audio=dict(common,type='audio',outcome='Clear to farthest marker')
        invalid=dict(audio,session='discarded',outcome='Invalid test')
        sample=dict(common,session='BLE',type='ble_sample',requested_phy='Coded',tx_phy='1M',rx_phy='1M',rssi_dbm='-80',status='0')
        missing=dict(sample,rssi_dbm='',status='1')
        a,b=summarize([audio,invalid,sample,missing])
        self.assertEqual(sum(next(iter(a.values())).values()),1)
        self.assertEqual(next(iter(b.values()))['values'],[-80])
        self.assertEqual(next(iter(b.values()))['reads'],2)
        self.assertIn(('My test',20.0,'Coded','1M','1M'),b)
    HEADER = "type,session,utc_ms,device_label,position,distance_m,elapsed_ms,requested_phy,tx_phy,rx_phy,rssi_dbm,status,outcome".split(",")

    def audio_row(self, session="A", distance="20", outcome="Clear to farthest marker"):
        return dict.fromkeys(self.HEADER, "") | dict(
            type="audio", session=session, utc_ms="100", device_label="Headset",
            position="Table", distance_m=distance, elapsed_ms="120000",
            status="Timer finished", outcome=outcome)

    def ble_row(self, distance=""):
        return dict.fromkeys(self.HEADER, "") | dict(
            type="ble_sample", session="B", utc_ms="101", device_label="Sensor",
            distance_m=distance, elapsed_ms="1000", requested_phy="Coded",
            tx_phy="1M", rx_phy="1M", rssi_dbm="-70", status="0")

    def run_cli(self, rows, header=None, suffix=""):
        stream = io.StringIO(newline="")
        writer = csv.DictWriter(stream, fieldnames=self.HEADER if header is None else header,
                                extrasaction="ignore")
        writer.writeheader()
        writer.writerows(rows)
        with tempfile.TemporaryDirectory() as tmp:
            file = Path(tmp) / "results.csv"
            file.write_text(stream.getvalue() + suffix, encoding="utf-8")
            return subprocess.run([sys.executable, str(Path(__file__).resolve().parents[1] / "analyze.py"), str(file)],
                                  capture_output=True, text=True, timeout=5)

    def assert_rejected(self, result):
        self.assertEqual(result.returncode, 2, result.stdout + result.stderr)
        self.assertEqual(result.stdout, "")
        self.assertIn("record", result.stderr.lower())
        self.assertNotIn("Traceback", result.stderr)

    def test_bad_distances_do_not_generate_evidence(self):
        for marker in ("nan", "inf", "-inf", "-1", "10001", "bad", ""):
            with self.subTest(marker=marker):
                self.assert_rejected(self.run_cli([self.audio_row(distance=marker)]))
        for marker in ("nan", "inf", "-1", "10001", "bad"):
            with self.subTest(ble_marker=marker):
                self.assert_rejected(self.run_cli([self.ble_row(marker)]))

    def test_duplicate_or_conflicting_audio_sessions(self):
        for rows in (
            [self.audio_row()] * 3,
            [self.audio_row(), self.audio_row(distance="21")],
            [self.audio_row(), self.audio_row(outcome="Invalid test")],
            [self.audio_row(session="")],
        ):
            with self.subTest(rows=rows):
                self.assert_rejected(self.run_cli(rows))

    def test_bad_shape_and_unknown_outcomes(self):
        cases = [
            ("unknown outcome", [self.audio_row(outcome="Unknown")], None, ""),
            ("duplicate header", [self.audio_row()], self.HEADER + ["distance_m"], ""),
            ("missing header", [self.audio_row()], self.HEADER[:-1], ""),
            ("short row", [self.audio_row()], None, "audio,B,101,Headset,Table,20\n"),
            ("unterminated quote", [self.audio_row()], None, '"unterminated'),
            ("wide row", [self.audio_row()], None, "audio,B,101,Headset,Table,20,1,,,,,Timer finished,First audible skip,extra\n"),
            ("unknown type", [self.audio_row() | {"type": "mystery"}], None, ""),
        ]
        for label, rows, header, suffix in cases:
            with self.subTest(case=label):
                self.assert_rejected(self.run_cli(rows, header=header, suffix=suffix))

    def test_distinct_sessions_and_nearer_loss(self):
        rows = [self.audio_row(session=f"trial{i}") for i in range(3)]
        valid = self.run_cli(rows + [self.ble_row()])
        self.assertEqual(valid.returncode, 0, valid.stderr)
        self.assertIn("clear 3/3", valid.stdout)
        self.assertIn("below any recorded loss", valid.stdout)
        self.assertIn("unmarked", valid.stdout)
        mixed = self.run_cli(rows + [self.audio_row(session="loss", distance="10", outcome="First audible skip")])
        self.assertEqual(mixed.returncode, 0, mixed.stderr)
        self.assertIn("clear 3/3", mixed.stdout)
        self.assertNotIn("below any recorded loss", mixed.stdout)
        self.assertIn("failure recorded", mixed.stdout)
        separate = self.run_cli(rows + [self.audio_row(session="other", distance="10", outcome="First audible skip") | {"position": "Raised"}])
        self.assertEqual(separate.returncode, 0, separate.stderr)
        self.assertIn("below any recorded loss", separate.stdout)
        empty = self.run_cli([])
        self.assertEqual(empty.returncode, 0, empty.stderr)
        self.assertIn("No valid audio observations.", empty.stdout)

if __name__=='__main__':unittest.main()
