"""Any other NAS, over SFTP, against a real sshd. Needs root and makes a throwaway user."""
import subprocess
r=lambda c:subprocess.run(c,shell=True,capture_output=True,text=True); S="src/ru/polka/nas/"; j="/usr/share/java/json-android.jar:lib/jsch.jar"
r("id polkatest >/dev/null 2>&1 || useradd -m -s /bin/bash polkatest; echo 'polkatest:Pa ss-1' | chpasswd; id polkaroot >/dev/null 2>&1 || useradd -o -u 0 -g 0 -M -d /root -s /bin/bash polkaroot; echo 'polkaroot:Pa ss-1' | chpasswd; mkdir -p /run/sshd; ssh-keygen -A >/dev/null; rm -rf /srv/polka-any; mkdir -p /srv/polka-any/media /srv/polka-any/docs/shut /srv/polka-any/.hidden; touch /srv/polka-any/file; chmod 700 /srv/polka-any/docs/shut; chown polkatest /srv/polka-any /srv/polka-any/media /srv/polka-any/docs")
r("echo 'polkatest ALL=(ALL) ALL' > /etc/sudoers.d/polkatest; chmod 440 /etc/sudoers.d/polkatest")
print(r("/usr/sbin/sshd -p 2230 -o ListenAddress=127.0.0.1 -o PasswordAuthentication=yes -o UsePAM=no -o PermitRootLogin=yes -o PidFile=/tmp/sshd2230.pid -o 'Subsystem=sftp internal-sftp'").stderr)
fp=r("ssh-keygen -lf /etc/ssh/ssh_host_ecdsa_key.pub").stdout.split()[1]
x=r(f"rm -rf /tmp/ta; mkdir /tmp/ta; javac -nowarn -encoding UTF-8 -cp {j} -d /tmp/ta "+" ".join(S+k+".java" for k in "Any AnyOps Syno Ssh Own Curve Immich Near Quick Throttle Errors Say Slices NasSide Pair Mirror Twin".split())+" test/ru/polka/nas/AnyTest.java"); print("\n".join("FAIL does not compile: "+l for l in x.stderr.splitlines() if "error:" in l))
x=r(f"JAVA_TOOL_OPTIONS= timeout 150 java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8 -cp {j}:/tmp/ta ru.polka.nas.AnyTest {fp} 2230 /srv/polka-any"); print(x.stdout,"\n".join(l for l in x.stderr.splitlines() if "Picked" not in l)); print("PASS to the end" if "after signing out" in x.stdout else "FAIL broke off before its end")
r("kill $(cat /tmp/sshd2230.pid); rm -rf /srv/polka-any; rm -f /etc/sudoers.d/polkatest; userdel -f polkaroot")
