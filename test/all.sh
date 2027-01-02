#!/bin/sh
# two scripts with one name for something would silently lose the second one
cat $(grep -o 'src="[a-z]*\.js"' assets/index.html | cut -d'"' -f2 | sed 's#^#assets/#') > /tmp/allp.js; node --check /tmp/allp.js || exit 1
# and a second function with a name already taken would silently replace the first
D=$(grep -ohE '^(async )?function [A-Za-z_$0-9]+' /tmp/allp.js | awk '{print $NF}' | sort | uniq -d); [ -z "$D" ] || { echo "taken twice: $D"; exit 1; }
# All page tests side by side, each with its own server. Prints a line per set.
cd "$(dirname "$0")/.."; n=5920
# the package carries the license and the notice of the repository
cmp LICENSE assets/polka-LICENSE.txt && cmp NOTICE.md assets/polka-NOTICE.txt || exit 1
for t in ${*:-seven ui new six audit audit2 queue link photo feed leave wid login peek qbit cam order space lang eng bar upd news share dav key pkgs bans props sweep priv task fast arr fix conts full film faces imm guard fresh sets vols calm cons typing play side routes place subs stacks lots few wol anyp pve rr c3 thr}; do n=$((n+1)); (s=$(date +%s); POLKA_PORT=$n timeout 420 python3 test/run_$t.py > /tmp/t_$t.txt 2>&1 || echo "FAIL $t broke off before its end"; echo "$t: $(grep -ac ^PASS /tmp/t_$t.txt) ok, $(( $(date +%s)-s )) s"; grep -aE "^FAIL|Error:|waiting for" /tmp/t_$t.txt | head -6) & done; wait
