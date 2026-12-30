#!/bin/bash
# Prints the results of a check (made-up data only) into this job's own log, packed, so they can be read from there.
cd "$1" || exit 0
tar -cJf /tmp/r.txz . ; ls -la /tmp/r.txz; echo "RESULT-BEGIN"; base64 -w 4000 /tmp/r.txz | sed 's/^/R:/'; echo "RESULT-END"
