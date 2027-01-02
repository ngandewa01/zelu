# TEST BRANCH ONLY: sets one value in an app's saved preferences (run as root on the emulator): qapref.sh <package> <file> <type> <name> <value>
P=$1; F=/data/data/$P/shared_prefs/$2.xml; T=$3; K=$4; V=$5
U=$(stat -c %u /data/data/$P)
if [ -f $F ]; then sed -i "s#<map */>#<map></map>#" $F; sed -i "/name=\"$K\"/d" $F; sed -i "s#</map>#<$T name=\"$K\" value=\"$V\" /></map>#" $F
else mkdir -p /data/data/$P/shared_prefs; echo "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><$T name=\"$K\" value=\"$V\" /></map>" > $F; fi
chown $U:$U $F; chmod 660 $F; restorecon $F 2>/dev/null; cat $F
