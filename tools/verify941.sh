#!/bin/bash
# Run after gradle :app:compileWorkContinuityJavaWithJavac using JDK 17, SDK 36 and FFmpeg.
set -eu
cd "$(dirname "$0")/.."
python3 tools/run_checks.py
python3 tools/run_stress.py
bash tools/check_launch941.sh
bash tools/check_device942.sh
python3 tools/check_ui940.py
python3 tools/check_baseline929.py
bash tools/check_device_metrics.sh
bash tools/check_settings935.sh
python3 tools/test_counter.py
python3 tools/check_480.py
python3 tools/check_hd.py
python3 tools/compare943.py
