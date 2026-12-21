import unittest
import sys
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
        invalid=dict(audio,outcome='Invalid test')
        sample=dict(common,type='ble_sample',requested_phy='Coded',tx_phy='1M',rx_phy='1M',rssi_dbm='-80',status='0')
        missing=dict(sample,rssi_dbm='',status='1')
        a,b=summarize([audio,invalid,sample,missing])
        self.assertEqual(sum(next(iter(a.values())).values()),1)
        self.assertEqual(next(iter(b.values()))['values'],[-80])
        self.assertEqual(next(iter(b.values()))['reads'],2)
        self.assertIn(('My test',20.0,'Coded','1M','1M'),b)
if __name__=='__main__':unittest.main()
