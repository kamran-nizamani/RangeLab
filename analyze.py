#!/usr/bin/env python3
"""Summarize an exported field log without inventing metres or signal gain."""
import argparse
import csv
import math
from collections import Counter, defaultdict
from statistics import median

HEADER = (
    "type", "session", "utc_ms", "device_label", "position", "distance_m",
    "elapsed_ms", "requested_phy", "tx_phy", "rx_phy", "rssi_dbm", "status", "outcome",
)
AUDIO_OUTCOMES = {"Clear to farthest marker", "First audible skip", "Audio cut out", "Invalid test"}
META_TYPES = {"ble_start", "ble_event", "ble_end"}


def read_rows(file):
    # DictReader alone silently collapses repeated headers and pads short rows.
    reader = csv.DictReader(file, strict=True)
    header = reader.fieldnames
    if header is None or len(header) != len(HEADER) or set(header) != set(HEADER):
        raise ValueError("record 1: expected one of each RangeLab CSV column")
    for record, row in enumerate(reader, 2):
        if None in row or any(value is None for value in row.values()):
            raise ValueError(f"record {record}: wrong number of CSV fields")
        yield row


def measured_distance(raw, record, optional=False):
    if optional and raw == "":
        return -1
    try:
        distance = float(raw)
    except (TypeError, ValueError):
        raise ValueError(f"record {record}: invalid measured distance") from None
    # Same finite 0..10000 m bounds as the Android record form.
    if not math.isfinite(distance) or not 0 <= distance <= 10000:
        raise ValueError(f"record {record}: measured distance must be finite and within 0..10000 m")
    return distance


def summarize(rows):
    audio = defaultdict(Counter)
    ble = defaultdict(lambda: {"reads": 0, "values": [], "sessions": set()})
    audio_sessions = set()
    ble_sessions = {}
    ble_samples = set()
    for record, r in enumerate(rows, 2):
        if r["type"] == "audio":
            session = r.get("session", "")
            if not session.strip() or session in audio_sessions:
                raise ValueError(f"record {record}: missing or repeated audio session")
            audio_sessions.add(session)
            if r["outcome"] not in AUDIO_OUTCOMES:
                raise ValueError(f"record {record}: unknown audio outcome")
            distance = measured_distance(r["distance_m"], record)
            if r["outcome"] == "Invalid test":
                continue
            key = (r["device_label"], r["position"], distance)
            audio[key][r["outcome"]] += 1
        elif r["type"] == "ble_sample":
            # The app records one elapsed-realtime value for each serialized
            # RSSI callback. UTC can change, so it is not the sample identity.
            session = r.get("session", "")
            if not session.strip() or session != session.strip():
                raise ValueError(f"record {record}: missing or invalid BLE session")
            elapsed_text = r.get("elapsed_ms", "")
            if not elapsed_text.isascii() or not elapsed_text.isdecimal():
                raise ValueError(f"record {record}: invalid BLE elapsed milliseconds")
            # Android records a nonnegative signed Java long. Avoid huge int
            # conversions; treat leading zeroes as the same sample identity.
            digits = elapsed_text.lstrip("0") or "0"
            if len(digits) > 19 or (len(digits) == 19 and digits > "9223372036854775807"):
                raise ValueError(f"record {record}: BLE elapsed milliseconds exceed supported range")
            identity = (session, int(digits))
            if identity in ble_samples:
                raise ValueError(f"record {record}: repeated BLE sample identity")
            ble_samples.add(identity)
            distance = measured_distance(r["distance_m"], record, optional=True)
            group = (r["device_label"], distance)
            if session in ble_sessions and ble_sessions[session] != group:
                raise ValueError(f"record {record}: conflicting BLE session device or marker")
            ble_sessions[session] = group
            # Compare actual negotiated modes, keep requested mode visible.
            key = (*group, r["requested_phy"], r["tx_phy"], r["rx_phy"])
            entry=ble[key]; entry["reads"]+=1;entry["sessions"].add(r["session"])
            try:
                value=int(r["rssi_dbm"])
                if r["status"]=="0" and -127<=value<=20:entry["values"].append(value)
            except (ValueError,TypeError):
                pass
        elif r["type"] not in META_TYPES:
            raise ValueError(f"record {record}: unknown RangeLab row type")
    return audio,ble

def report(rows):
    audio,ble=summarize(rows)
    print("AUDIO · listener observations by actual marker")
    if not audio: print("No valid audio observations.")
    first_loss = {}
    for (device, position, metres), counts in audio.items():
        if counts["First audible skip"] or counts["Audio cut out"]:
            group = (device, position)
            first_loss[group] = min(first_loss.get(group, metres), metres)
    for (device,position,metres), counts in sorted(audio.items()):
        clear=counts["Clear to farthest marker"]; total=sum(counts.values())
        loss = first_loss.get((device, position), math.inf)
        verdict = ("3+ clear observations below any recorded loss"
                   if clear >= 3 and clear == total and metres < loss
                   else "More evidence needed / failure recorded")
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
    try:
        with open(args.csv, encoding="utf-8-sig", newline="") as f:
            report(read_rows(f))
    except (csv.Error, UnicodeError, OSError, ValueError) as error:
        parser.exit(2, f"{args.csv}: invalid input record or file: {error}\n")
