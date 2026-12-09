#!/usr/bin/env bash
# Runs every quality gate in one go and says at the end which held.
#
#   tools/gates.sh            everything that runs on the PC
#   tools/gates.sh --device   the same, and the engines' CRAP, measured on the virtual tablet
#
# The engines only run on a device, so their coverage is measured there. Gradle starts the virtual
# tablet for it; one that was left running is stopped first, because the two cannot share it.
set -u
cd "$(dirname "$0")/.."
failed=()

step() { # name, command...
    local name="$1"; shift
    echo "== $name"
    "$@" || failed+=("$name")
}

crap() { python tools/crap_jacoco.py "$1" --top 3 | tail -5; return "${PIPESTATUS[0]}"; }

step "build, warnings, detekt, lint, Konsist, PC tests" ./gradlew build -q
step "duplication (CPD)" ./gradlew cpdCheck -q
step "mutation (PIT, domain)" ./gradlew :domain:pitest -q
step "coverage for CRAP" ./gradlew :app:createDebugUnitTestCoverageReport :data:createDebugUnitTestCoverageReport -q
step "CRAP domain" crap domain/build/reports/jacoco/test/jacocoTestReport.xml
step "CRAP app" crap app/build/reports/coverage/test/debug/report.xml
step "CRAP data" crap data/build/reports/coverage/test/debug/report.xml

if [ "${1:-}" = "--device" ]; then
    bash tools/device-tests.sh --stop
    step "engine tests on the virtual tablet" ./gradlew \
        :engine-pdf:createManagedDeviceDebugAndroidTestCoverageReport \
        :engine-epub:createManagedDeviceDebugAndroidTestCoverageReport \
        :engine-ink:createManagedDeviceDebugAndroidTestCoverageReport -q --continue
    for engine in engine-pdf engine-epub engine-ink; do
        step "CRAP $engine" crap "$engine/build/reports/coverage/androidTest/debug/managedDevice/report.xml"
    done
fi

echo
if [ ${#failed[@]} -eq 0 ]; then echo "Every gate held."; exit 0; fi
echo "Gates that did not hold:"; printf '  %s\n' "${failed[@]}"; exit 1
