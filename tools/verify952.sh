#!/bin/bash
# SDK/D8 or Gradle compiled classes via RECORDER_CLASSES; set ANDROID_HOME and ANDROID_PLATFORM_JAR.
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
python3 tools/compare943.py
python3 tools/replay944.py

python3 tools/replay945.py

python3 tools/replay946.py

python3 tools/replay947.py
python3 tools/replay948.py
bash tools/check_gallery960.sh
