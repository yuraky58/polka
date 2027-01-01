// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.IOException;
import org.json.*;

/** ANY: what a NAS without DSM is asked and told to do with its containers and disks. The page names one of these works and never sends a command of its own. Pure Java. */
final class AnyOps {
    private static final String DOCKER = "command -v docker >/dev/null || exit 127; "; static final String CONTS = DOCKER + "docker ps -a --no-trunc --format '{{json .}}'";
    /** Only reads. A disk that sleeps is left asleep, and without the rights of an administrator SMART is simply not there. */
    static final String DISKS = "echo '@lsblk'; lsblk -J -b -d -o NAME,SIZE,MODEL,SERIAL,ROTA,TYPE,TRAN 2>/dev/null\n"
        + "echo '@ini'; cat /var/local/emhttp/disks.ini 2>/dev/null\necho '@md'; cat /proc/mdstat 2>/dev/null\necho '@zpool'; zpool list -Hp -o name,size,alloc,free,health 2>/dev/null\necho '@zstat'; zpool status -LP 2>/dev/null\n"
        + "echo '@warm'; for h in /sys/class/hwmon/hwmon*; do case \"$(cat $h/name 2>/dev/null)\" in drivetemp) d=$(ls $h/device/block 2>/dev/null | head -n 1);; nvme) d=$(ls -d $h/device/nvme*n1 $h/device/device/nvme*n1 2>/dev/null | head -n 1); d=${d##*/};; *) continue;; esac; [ -n \"$d\" ] && echo \"$d $(cat $h/temp1_input 2>/dev/null)\"; done\n"
        + "echo '@me'; id -u\nif [ \"$(id -u)\" = 0 ] && command -v smartctl >/dev/null; then for p in /sys/block/*; do d=${p##*/}; case $d in sd*|nvme*n*|hd*) ;; *) continue;; esac; echo \"@smart $d\"; smartctl -n standby -j -H -A /dev/$d 2>/dev/null; echo; done; fi\nexit 0";

    private static String name(JSONObject a, String like) throws IOException { String n = a.optString("name"); if (n.length() > 128 || !n.matches(like)) throw new Syno.ApiError(418, "SSH"); return n; }
    private static final String CONT = "[a-zA-Z0-9][a-zA-Z0-9_.-]*", DISK = "sd[a-z]{1,3}|hd[a-z]|nvme\\d+n\\d+", POOL = "[a-zA-Z][a-zA-Z0-9_.-]*";

    static JSONObject run(Any s, JSONObject a) throws IOException, JSONException {
        String op = a.getString("op"), c; boolean root = a.optBoolean("root");
        if (op.equals("conts")) c = CONTS; else if (op.equals("load")) c = DOCKER + "docker stats --no-stream --no-trunc --format '{{json .}}'";
        else if (op.equals("start") || op.equals("stop") || op.equals("restart")) c = DOCKER + "docker " + op + " " + name(a, CONT); else if (op.equals("log")) c = DOCKER + "docker logs --timestamps --tail 400 " + name(a, CONT) + " 2>&1";
        else if (op.equals("disks")) c = DISKS; else if (op.equals("test")) c = "smartctl -t short /dev/" + name(a, DISK); else if (op.equals("scrub")) c = "zpool scrub " + name(a, POOL); else if (op.equals("scrubstop")) c = "zpool scrub -s " + name(a, POOL); else throw new Syno.ApiError(102, "SSH");
        return new JSONObject().put("out", s.exec(c, null, root));
    }
}
