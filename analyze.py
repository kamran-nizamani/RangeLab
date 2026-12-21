#!/usr/bin/env python3
"""Summarize an exported field log without inventing metres or signal gain."""
import argparse
import csv
from collections import Counter, defaultdict
from statistics import median

def summarize(rows):
    audio = defaultdict(Counter)
    ble = defaultdict(lambda: {"reads": 0, "values": [], "sessions": set()})
    for r in rows:
        if r["type"] == "audio":
            if r["outcome"] == "Invalid test":
                continue
            key = (r["device_label"],r["position"],float(r["distance_m"]))
            audio[key][r["outcome"]] += 1
        elif r["type"] == "ble_sample":
            # Compare actual negotiated modes, keep requested mode visible.
            key = (r["device_label"],float(r["distance_m"] or -1),r["requested_phy"],r["tx_phy"],r["rx_phy"])
            entry=ble[key]; entry["reads"]+=1;entry["sessions"].add(r["session"])
            try:
                value=int(r["rssi_dbm"])
                if r["status"]=="0" and -127<=value<=20:entry["values"].append(value)
            except (ValueError,TypeError):
                pass
    return audio,ble

def report(rows):
    audio,ble=summarize(rows)
    print("AUDIO · listener observations by actual marker")
    if not audio: print("No valid audio observations.")
    for (device,position,metres), counts in sorted(audio.items()):
        clear=counts["Clear to farthest marker"]; total=sum(counts.values())
        verdict="3+ clear observations and no failure at this marker" if clear>=3 and clear==total else "More evidence needed / failure recorded"
        print(f"{device} | {position} | {metres:g} m | clear {clear}/{total} | {verdict}")
    print("\nBLE · observed PHY (includes requested value)")
    if not ble: print("No BLE measurements.")
    for (device,metres,requested,tx,rx), r in sorted(ble.items()):
        valid=r["values"]; m=f"{median(valid):g} dBm" if valid else "unavailable"
        marker="unmarked" if metres<0 else f"{metres:g} m"
        print(f"{device} | {marker} | requested {requested}, TX {tx}, RX {rx} | {len(valid)}/{r['reads']} valid reads | median {m} | {len(r['sessions'])} sessions")
    print("\nDistances are listener-entered. RSSI read success is not packet delivery rate.")
    print("Coded mode observation does not establish the S=8 setting or audio range.")

if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("csv",help="RangeLab-results.csv")
    args=parser.parse_args()
    with open(args.csv,encoding="utf-8-sig",newline="") as f:
        report(csv.DictReader(f))
