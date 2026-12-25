#!/usr/bin/env python3
"""Imprime cada caso de los XML de JUnit: clase, nombre, PASS/FAIL/SKIP y tiempo. Uso: resumen_junit.py <xml>..."""
import sys, xml.etree.ElementTree as ET
tot = {"PASS": 0, "FAIL": 0, "SKIP": 0}
for f in sys.argv[1:]:
    r = ET.parse(f).getroot()
    for c in r.iter("testcase"):
        st = "FAIL" if (c.find("failure") is not None or c.find("error") is not None) else ("SKIP" if c.find("skipped") is not None else "PASS")
        tot[st] += 1
        print(f"{st}  {c.get('classname').split('.')[-1]} :: {c.get('name')}  ({c.get('time')}s)")
print(f"TOTAL: {sum(tot.values())} · PASS {tot['PASS']} · FAIL {tot['FAIL']} · SKIP {tot['SKIP']}")
