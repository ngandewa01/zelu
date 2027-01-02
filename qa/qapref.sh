# TEST BRANCH ONLY: sets one value in an app's saved preferences (run as root on the emulator): qapref.sh <package> <file> <type> <name> <value>
P=$1; F=/data/data/$P/shared_prefs/$2.xml; T=$3; K=$4; V=$5
U=$(stat -c %u /data/data/$P)
if [ -f $F ] && grep -q "name=\"$K\"" $F; then sed -i "s#<$T name=\"$K\" value=\"[^\"]*\" */>#<$T name=\"$K\" value=\"$V\" />#" $F
elif [ -f $F ]; then sed -i "s#</map>#    <$T name=\"$K\" value=\"$V\" />\n</map>#" $F
else mkdir -p /data/data/$P/shared_prefs; printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n    <%s name="%s" value="%s" />\n</map>\n' $T $K $V > $F; fi
chown $U:$U $F; restorecon $F 2>/dev/null; grep "name=\"$K\"" $F
