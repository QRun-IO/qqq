#!/bin/sh
# SPDX-License-Identifier: Apache-2.0
# Keep the script out of sh -c so Windows does not split the quoted arguments.
set -eu
report=target/site/jacoco/index.html
if [ ! -f "$report" ]; then
   echo "No JaCoCo coverage report here."
   exit 0
fi

echo "JaCoCo coverage summary ($report)"
if ! command -v xpath >/dev/null 2>&1; then
   echo "Install xpath to display the summary."
   exit 0
fi

xpath -n -q -e '/html/body/table/tfoot/tr[1]/td/text()' "$report" |
   awk 'BEGIN { split("Element,Instructions Missed,Instruction Coverage,Branches Missed,Branch Coverage,Complexity Missed,Complexity Hit,Lines Missed,Lines Hit,Methods Missed,Methods Hit,Classes Missed,Classes Hit", labels, ",") }
        NR > 1 { printf "%-20s %s\n", labels[NR], $0 }'
