#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""What the tour of run.py cannot see on a plain emulator: a phone with a Google account that receives
new contacts, Shizuku, an AI service, a recorded call and its summary, the assistant.

Usage: deep.py <apk> <output folder> <shizuku.apk> [parts]
The Google account is a row in the emulator's own database and the AI service is fake_google.py:
nothing here talks to anybody.
"""
import shutil
import json, os, re, subprocess, sys, time
from run import APK, MAIN, OUT, PKG, adb, active, back, box, find, gsm, launch, problems, reach, see, settings, settle, sh, shot, slide, tab, tap, tree, write
import run

SHIZUKU = sys.argv[3]
HOST = "generativelanguage.googleapis.com"
SECOND = "api.groq.com"
ACCOUNT = "essai.joynix@example.com"
LOG = "google.log"
HERE = os.path.dirname(os.path.abspath(__file__))


def root():
    adb("root"); time.sleep(3); adb("wait-for-device")


def booted():
    for _ in range(90):
        if sh("getprop sys.boot_completed").strip() == "1" and "com.android.systemui" in sh("dumpsys window | grep mCurrentFocus") + sh("pidof com.android.systemui") or sh("pidof com.android.systemui").strip():
            break
        time.sleep(2)
    # An app installed before the user's storage is open gets no folder of its own, and stops each time it starts.
    for i in range(90):
        if "RUNNING_UNLOCKED" in sh("am get-started-user-state 0"):
            break
        time.sleep(2)
    print("  storage open after", i * 2, "s")
    time.sleep(12)
    sh("settings put system screen_off_timeout 1800000; svc power stayon true; input keyevent 82; wm dismiss-keyguard")


def openssl(*a):
    subprocess.run(["openssl", *a], check=True, capture_output=True)


def world():
    """A Google account in the phone, and the fake service behind Google's name. Both need the system stopped."""
    openssl("req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "30", "-keyout", "ca.key", "-out", "ca.pem", "-subj", "/CN=Joynix test CA", "-addext", "basicConstraints=critical,CA:TRUE")
    openssl("req", "-newkey", "rsa:2048", "-nodes", "-keyout", "srv.key", "-out", "srv.csr", "-subj", "/CN=" + HOST)
    open("san.txt", "w").write("subjectAltName=DNS:" + HOST + ",DNS:" + SECOND)
    openssl("x509", "-req", "-in", "srv.csr", "-CA", "ca.pem", "-CAkey", "ca.key", "-CAcreateserial", "-days", "30", "-extfile", "san.txt", "-out", "srv.pem")
    name = subprocess.run(["openssl", "x509", "-in", "ca.pem", "-subject_hash_old", "-noout"], capture_output=True, text=True).stdout.strip() + ".0"
    subprocess.Popen(["sudo", sys.executable, f"{HERE}/fake_google.py", "srv.pem", "srv.key", LOG])
    root()
    open("hosts", "w").write("127.0.0.1 localhost\n::1 ip6-localhost\n10.0.2.2 " + HOST + "\n10.0.2.2 " + SECOND + "\n")
    adb("push", "hosts", "/data/local/tmp/hosts"); adb("push", "ca.pem", "/data/local/tmp/" + name)
    sh("stop"); time.sleep(4)
    print(sh(f"""
      chmod 644 /data/local/tmp/hosts; chcon u:object_r:system_file:s0 /data/local/tmp/hosts; mount --bind /data/local/tmp/hosts /system/etc/hosts
      mkdir -p /data/local/tmp/ca; cp /apex/com.android.conscrypt/cacerts/* /data/local/tmp/ca/; cp /data/local/tmp/{name} /data/local/tmp/ca/
      chown -R root:root /data/local/tmp/ca; chmod 755 /data/local/tmp/ca; chmod 644 /data/local/tmp/ca/*; chcon -R u:object_r:system_security_cacerts_file:s0 /data/local/tmp/ca
      mount --bind /data/local/tmp/ca /apex/com.android.conscrypt/cacerts; mount --bind /data/local/tmp/ca /system/etc/security/cacerts
      ls /apex/com.android.conscrypt/cacerts | grep {name}; tail -1 /system/etc/hosts
      sqlite3 /data/system_ce/0/accounts_ce.db "insert or ignore into accounts(name,type,password) values('{ACCOUNT}','com.google','')"
      sqlite3 /data/system_de/0/accounts_de.db "insert or ignore into accounts(_id,name,type) select 1,'{ACCOUNT}','com.google'"
      sqlite3 /data/system_de/0/accounts_de.db "select _id,name,type from accounts"
    """).strip())
    sh("start"); booted()
    print("  account:", sh("dumpsys account | grep -m2 'Account {'").strip())
    print("  service:", sh(f"ping -c1 -W1 {HOST} | head -1").strip())


def hide_keys():
    """Escape closes the keyboard; without one it would leave the page."""
    if "mInputShown=true" in sh("dumpsys input_method | grep mInputShown"):
        sh("input keyevent 111"); time.sleep(0.8)


def contacts():
    """Android 16 and later refuse contacts meant for the phone itself when an online account is the place for new ones."""
    print("  default:", sh(f"content call --uri content://com.android.contacts --method setDefaultAccountForNewContacts --extra key_default_account_state:i:3 --extra account_name:s:{ACCOUNT} --extra account_type:s:com.google").strip()[-300:])
    said = sh("content insert --uri content://com.android.contacts/raw_contacts --bind account_name:n: --bind account_type:n: 2>&1").strip()
    refused = "Cannot" in said
    print("  the phone refuses its own memory:", refused, "|", said[:220].replace("\n", " "))
    if not refused:
        print("  (this Android does not have the rule: the rest still tests the forms)")
    launch(); tap("Masquer le clavier", must=False, tries=1)
    tab("Contacts"); tap("Nouveau contact", must=False) or tap("Ajouter", must=False); time.sleep(1)
    tap("Prénom"); sh("input text Zelda"); tap("Téléphone", exact=True, must=False); sh("input text 0639980011"); hide_keys()
    shot("new-contact"); tap("Enregistrer", exact=True, wait=3); shot("contact-saved")
    rows = sh("content query --uri content://com.android.contacts/raw_contacts --projection display_name:account_name:account_type:deleted")
    line = next((l for l in rows.splitlines() if "Zelda" in l), "")
    print("  saved:", line)
    if not line:
        problems.append("a new contact was not saved on a phone with a Google account")
    elif refused and ACCOUNT not in line:
        problems.append("the new contact is not in the account the phone chose: " + line)
    # Changing it, then the file.
    back(2); launch(); tab("Contacts"); tap("Zelda", must=False); tap("Modifier", must=False); tap("Entreprise"); sh("input text Atelier"); hide_keys()
    tap("Enregistrer", exact=True, wait=3); shot("contact-changed")
    if "Atelier" not in sh("content query --uri content://com.android.contacts/data --projection data1 --where \"mimetype='vnd.android.cursor.item/organization'\""):
        problems.append("changing a contact did not work")
    settings("Gérer les contacts"); time.sleep(1); shot("transfer")
    reach("Importer un fichier", wait=3)
    if not tap("contacts.vcf", must=False, tries=2, wait=5):
        tap("Show roots", must=False, tries=1); tap("Downloads", must=False, tries=1, wait=2); tap("contacts.vcf", wait=5)
    shot("vcf-imported")
    rows = sh("content query --uri content://com.android.contacts/raw_contacts --projection display_name:account_type")
    if "Camille" not in rows:
        problems.append("importing a .vcf did not work on a phone with a Google account")
    settings("Gérer les contacts"); tap("Importer", exact=True, wait=6, must=False); shot("google-import")
    sh("rm -f /sdcard/Download/contacts-*.vcf")
    tap("Enregistrer", exact=True, wait=3); tap("SAVE", must=False, wait=6) or tap("Save", must=False, wait=6); shot("exported")
    name = sh("ls /sdcard/Download/ | grep '^contacts-' | head -1").strip()
    cards = sh(f"grep -c BEGIN:VCARD /sdcard/Download/{name}").strip() if name else "0"
    people = sh("content query --uri content://com.android.contacts/contacts --projection _id").count("_id=")
    print(f"  exported {cards} of {people}")
    if cards != str(people):
        problems.append(f"export: {cards} people in the file instead of {people}")


def copies():
    """Google contacts written a second time, in the phone itself."""
    settings("Gérer les contacts"); time.sleep(2); shot("copy-before")
    before = sh("content query --uri content://com.android.contacts/raw_contacts --projection account_type").count("Row:")
    if not tap("Copier", exact=True, wait=2, must=False):
        print("  nothing to copy"); return
    tap("Copier", exact=True, wait=8, must=False, lowest=True); shot("copy-after")
    rows = sh("content query --uri content://com.android.contacts/raw_contacts --projection account_type:display_name")
    print(f"  rows: {before} before, {rows.count('Row:')} after; in the phone: {rows.count('account_type=NULL')}")
    if "account_type=NULL" not in rows:
        problems.append("the Google contacts were not copied to the phone")
    print("  place for new contacts:", sh("content call --uri content://com.android.contacts --method getDefaultAccountForNewContacts").strip()[-200:])
    launch(); tab("Contacts", must=False); time.sleep(2); shot("copy-list"); print("  Zelda is shown", len(run.every("Zelda")), "time(s)")


def shizuku():
    adb("install", "-r", SHIZUKU, timeout=180)
    lib = re.sub(r"base\.apk$", "", sh("pm path moe.shizuku.privileged.api").strip().split("\n")[0].replace("package:", "")) + "lib/x86_64/libshizuku.so"
    # As the shell user, like on a real phone. Leaving root would restart adb, and stop the server with it.
    print("  start:", sh(f"su shell {lib}", timeout=40).strip()[-160:])
    time.sleep(3)
    print("  server:", sh("ps -A -o USER,NAME | grep shizuku").strip())
    for op in ("USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW", "ACCESS_RESTRICTED_SETTINGS"):
        sh(f"appops set {PKG} {op} deny")
    sh(f"am force-stop {PKG}"); settings("Autorisations et réglages"); shot("health")
    reach("Tester", wait=3, must=False); shot("shizuku-question")
    tap("Allow all the time", must=False, wait=3) or tap("Autoriser", must=False, wait=3); time.sleep(3); shot("shizuku-allowed")
    settings("Autorisations et réglages", must=False); time.sleep(2); shot("health-quick")
    if tap("Autoriser en un geste", wait=8):
        shot("health-granted")
        for op in ("USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW", "ACCESS_RESTRICTED_SETTINGS"):
            got = sh(f"appops get {PKG} {op}").strip().replace("\n", " ")
            print("  ", op, got)
            if op != "SYSTEM_ALERT_WINDOW" and "allow" not in got:
                problems.append(f"Shizuku did not grant {op}: {got}")
        print("   battery:", PKG in sh("cmd deviceidle whitelist"))
    print("  user service:", sh("ps -A -o USER,NAME | grep recorder").strip())


def key(text):
    """Types into the key field of the AI page."""
    # The card above says "paste your key below": only the field itself has these exact words.
    reach("Collez votre clé", wait=1)
    time.sleep(1.5); sh(f"input text {text}"); time.sleep(1)
    # The keyboard moves the page while it opens: the "done" key does the same as the button.
    shot("key-typed"); sh("input keyevent 66"); time.sleep(2)


def ai():
    settings("Résumé par IA"); shot("ai-empty")
    key("AIzaWRONG0000000000"); shot("ai-consent"); tap("J'ai compris", must=False, wait=5); time.sleep(4); shot("ai-refused")
    see("API key not valid")
    tap("Retirer la clé", exact=True, wait=1.5); shot("ai-remove"); tap("Retirer la clé", exact=True, wait=2, lowest=True)
    key("AIzaTEST0000000000"); time.sleep(6); shot("ai-ready"); see("Fonctionne")
    # The keyboard still stands over the switch: "back" puts it away first.
    sh("input keyevent 4"); time.sleep(1)
    settings("Résumé par IA", must=False)
    reach("Enregistrer tous les appels", wait=2); tap("J'ai compris", must=False, wait=2) or tap("Accepter", must=False, wait=2); shot("ai-record-all")


def summary():
    settle(); launch(); back()
    gsm("call 0639981240"); time.sleep(6); slide(must=False)
    if not active():
        gsm("accept 0639981240")
    time.sleep(4); shot("recording")
    time.sleep(12); gsm("cancel 0639981240"); time.sleep(2.5); shot("after-call-working"); time.sleep(8); shot("after-call-summary")
    log = open(LOG).read() if os.path.exists(LOG) else ""
    sent = [json.loads(l) for l in log.splitlines() if '"sound"' in l and '"mime": "audio' in l]
    print("  sent:", sent[-1:])
    if not sent:
        problems.append("the recording never reached the AI service")
    sh("cmd statusbar expand-notifications"); time.sleep(2); shot("summary-notification"); see("Rendez-vous chez le dentiste")
    sh("cmd statusbar collapse"); time.sleep(1)
    settings("Enregistrements", must=False); time.sleep(1); shot("recordings-summary")


def text_answers(journal):
    return sum("takes it by itself" in l for l in journal.splitlines())


def saved(name):
    """A switch of the app, as it is written down."""
    return f'name="{name}">true<' in sh(f"cat /data/data/{PKG}/shared_prefs/*.xml")


def journal(word):
    return "\n".join(l for l in sh(f"cat /data/data/{PKG}/files/journal.txt").splitlines() if word in l)


def logs(word=""):
    """The logbook: everything the app did, by subject."""
    return "\n".join(l for l in sh(f"cat /data/data/{PKG}/files/log/now.txt").splitlines() if word in l)


def console(word=""):
    return "\n".join(l for l in sh(f"cat /data/data/{PKG}/files/console.txt").splitlines() if word in l)


def verdict(name, wanted):
    """Presses the check of the console, and compares what it says."""
    settings("Liaison avancée"); time.sleep(3); reach("Console Shizuku", wait=3); tap("Tout vérifier", exact=True, wait=5)
    for _ in range(20):
        time.sleep(3)
        said = [n.get("text") for n in run.tree() if any(w in n.get("text", "") for w in ("Tout fonctionne", "Ça fonctionne", "ne tient pas", "ne répond pas"))]
        if said: break
    shot(name); print(f"  {name}: {said}")
    if not said or wanted not in said[0]: problems.append(f"{name}: {said} instead of {wanted}"); print(console()[-6000:])


def link():
    """Both ways to our own part, what happens when it dies, and what comes back after an update."""
    settings("Liaison avancée"); time.sleep(4); shot("link-page")
    verdict("link-usual", "Tout fonctionne")
    sh("pkill -f phone:[r]ecorder"); time.sleep(8)
    if "linked" not in console().rsplit("ended", 1)[-1] or "ended" not in console(): problems.append("the lost link did not come back"); print(console()[-3000:])
    # What the phones get where Shizuku cannot start a service: our own process, and nothing else. It stays so for the parts that follow.
    reach("Chemin utilisé", wait=2); tap("Celui de l'appli", exact=True, wait=8); verdict("link-direct", "Ça fonctionne")
    print("  processes:", sh("ps -A -o USER,NAME,ARGS | grep phone: | grep -v grep").strip())
    sh(f"am force-stop {PKG}"); time.sleep(2); settings("Liaison avancée"); time.sleep(3); reach("Console Shizuku", wait=3); time.sleep(6); shot("link-again")
    if "linked, DIRECT" not in console()[-1500:]: problems.append("our own process does not come back with the app"); print(console()[-2500:])
    sh("pkill -f phone:[d]irect"); time.sleep(8)
    if "linked, DIRECT" not in console().rsplit("ended", 1)[-1]: problems.append("our own process did not come back"); print(console()[-3000:])
    # What the user gave comes back after an update.
    settings("Liaison avancée"); time.sleep(4)
    me = f"{PKG}/io.github.joynix28.dialer.system.MicAccessService"
    sh(f"appops set {PKG} ACCESS_RESTRICTED_SETTINGS allow; settings put secure enabled_accessibility_services {me}; settings put secure accessibility_enabled 1"); time.sleep(2)
    reach("Administrateur de l'appareil", wait=5); shot("link-admin"); reach("Remettre mes autorisations toute seule", wait=6); reach("Aider Shizuku à rester allumé", must=False, wait=5); shot("link-keep")
    print("  administrator:", PKG in sh("dumpsys device_policy | grep -A3 'Enabled Device Admins'"), "| secure:", sh(f"dumpsys package {PKG} | grep WRITE_SECURE_SETTINGS | tail -1").strip(), "| Shizuku:", sh("dumpsys package moe.shizuku.privileged.api | grep WRITE_SECURE_SETTINGS | tail -1").strip())
    if "system.Admin" not in sh("dumpsys device_policy"): problems.append("the app is not an administrator")
    sh("settings put secure enabled_accessibility_services ''"); sh(f"appops set {PKG} ACCESS_RESTRICTED_SETTINGS deny")
    apk = sh(f"pm path {PKG}").strip().removeprefix("package:"); sh(f"cp {apk} /data/local/tmp/same.apk")
    # As from a downloaded file: Android itself closes the restricted settings then.
    print("  update:", sh("pm install -r --package-source 4 /data/local/tmp/same.apk", timeout=120).strip(), "|", sh(f"appops get {PKG} ACCESS_RESTRICTED_SETTINGS").strip()); time.sleep(25)
    if "MicAccessService" not in sh("settings get secure enabled_accessibility_services"): problems.append("accessibility did not come back after the update")
    if "allow" not in sh(f"appops get {PKG} ACCESS_RESTRICTED_SETTINGS"): problems.append("the restricted settings did not come back after the update")
    if "system.Admin" not in sh("dumpsys device_policy"): problems.append("the update took the administrator away")
    print(console("put back")); print(console("permissions are")); print(console("still missing"))
    # A start of the phone, as the app hears of it.
    sh("settings put secure enabled_accessibility_services ''"); sh(f"am broadcast -a android.intent.action.BOOT_COMPLETED -p {PKG}"); time.sleep(12)
    if "MicAccessService" not in sh("settings get secure enabled_accessibility_services"): problems.append("accessibility did not come back after a restart")
    launch(); time.sleep(3); settings("Liaison avancée"); time.sleep(3); shot("link-after-update")
    reach("Administrateur de l'appareil", wait=4)
    if "system.Admin" in sh("dumpsys device_policy"): problems.append("the administrator cannot be given back")


def slowly(text, name):
    for i in range(0, len(text), 3):
        sh("input text '" + text[i:i + 3].replace(" ", "%s") + "'"); time.sleep(4)
    shot(name); sh("input keyevent 66"); time.sleep(2)


def typed():
    """The user types, a voice says it. First with the phone alone, then answered in writing, with the AI writing the caller's words in English."""
    # The recording moves all the time, and Android only describes a screen that stands still.
    settings(); tap("Enregistrement automatique", wait=2, lowest=True); tap("Quand je touche Enregistrer", exact=True, must=False, tries=2)
    settings("Parler en texte"); shot("text-page")
    if not saved("text_call"): tap("Parler en texte", exact=True, wait=2, lowest=True)
    shot("text-on")
    for i in range(4):
        sh("input swipe 540 1800 540 700 700"); time.sleep(1.5); shot(f"text-page-{i}")
    settings("Langues de vos appels"); shot("languages"); reach("Allemand", wait=1.5); shot("languages-ticked")
    # The words of a language, as the phone would fetch them.
    settings("Parler en texte"); reach("Télécharger", must=False, wait=5); shot("text-words"); tap("Download", exact=True, must=False, wait=60); shot("text-words-2"); settings("Parler en texte"); sh("input swipe 540 1700 540 900 700"); time.sleep(3); shot("text-words-3"); print("  ears:", [n.get("text") for n in run.tree() if "Internet" in n.get("text", "") or "télécharg" in n.get("text", "").lower()])
    settle(); back(2); gsm("call 0199004520"); time.sleep(6); shot("text-ringing"); slide(must=False)
    if not active(): gsm("accept 0199004520")
    time.sleep(4); shot("text-button"); tap("Parler en texte", exact=True, wait=3); tap("Allow", must=False, tries=1); tap("Autoriser", must=False, tries=1); shot("text-opening"); time.sleep(6); shot("text-hello")
    sh("input tap 540 1374"); time.sleep(6)
    # A few letters at a time: this slow machine throws away the keys it could not take within ten seconds.
    slowly("Je vous entends bien.", "text-typed"); shot("text-saying"); time.sleep(5); shot("text-said")
    # Android does not describe this page: touched where things are.
    sh("input keyevent 4"); time.sleep(2); shot("text-buttons"); sh("input tap 948 575"); time.sleep(12); shot("text-options"); sh("input keyevent 4"); time.sleep(6); shot("text-options-closed")
    # The loudspeaker, on and off, once each: what the button shows and what is heard follow the touch.
    sh("input tap 864 2087"); time.sleep(4); shot("text-loud-1"); sh("input tap 864 2087"); time.sleep(4); shot("text-loud-2"); sh("input tap 823 575"); time.sleep(4); shot("text-loud-3")
    print("  mic muted:", sh("dumpsys audio | grep -m1 -i 'mic mute'").strip()[:160]); sh("input tap 210 2087"); time.sleep(6); shot("text-back"); print("  mic muted after:", sh("dumpsys audio | grep -m1 -i 'mic mute'").strip()[:160])
    gsm("cancel 0199004520"); time.sleep(5); shot("text-after")
    j = journal(" text"); print("  journal:\n" + j[-2500:]); print("  sound:\n" + logs(" sound: ")[-3500:]); print("  text:\n" + logs(" text: ")[-3500:])
    said = logs("wanted on"); print("  loudspeaker:", said.count("wanted on"), "wishes")
    if "wanted on" not in logs() and "nowhere to go" not in logs(): problems.append("the loudspeaker button did nothing")
    peaks = [int(x) for x in re.findall(r"out=\d+/(\d+)", j)]; print("  loudest on the line:", peaks)
    if not peaks or max(peaks) < 500: problems.append(f"the typed words never reached the line: {peaks}")
    if j.count(": whole") < 2: problems.append("the voice did not say the greeting and the sentence")
    # Answered in writing: Groq writes, in English.
    settings("Résumé par IA", must=False); key("gsk_test0000000000000000"); time.sleep(5)
    settings("Parler en texte"); reach("Transcrire l'autre personne", wait=1.5); shot("text-writers"); tap("L'IA", exact=True, wait=2, lowest=True); shot("text-writer-ai")
    open("english", "w").close(); os.path.exists(LOG) and subprocess.run(["sudo", "truncate", "-s", "0", LOG])
    settle(); back(2); gsm("call 0199004521"); time.sleep(6); tap("Par écrit", exact=True, must=False, wait=9) or sh("input tap 906 1833"); time.sleep(4); shot("text-answered")
    for i in range(3): time.sleep(5); shot(f"text-written-{i}")
    slowly("Yes, I hear you.", "text-typed-2"); time.sleep(6); shot("text-english")
    gsm("cancel 0199004521"); time.sleep(8); os.remove("english")
    log = [json.loads(l) for l in open(LOG).read().splitlines()] if os.path.exists(LOG) else []
    print("  asked:", [k.get("asked") for k in log if "asked" in k][:4]); j = journal(" text") + "\n" + journal("they speak"); print("  journal:\n" + j[-2500:])
    if "they speak en now" not in j: problems.append("the change of language was not noticed")
    if "said in en" not in j: problems.append("the voice did not follow the language")
    tab("Appels", must=False); time.sleep(2); tap("01 99 00 45 21", exact=True, must=False, wait=3); tap("Historique", exact=True, must=False, wait=3); shot("text-history"); tap("Conversation écrite", must=False, tries=2, wait=3); shot("text-kept")
    # As it was: what follows needs a recording.
    settings(); tap("Enregistrement automatique", wait=2, lowest=True); tap("Tous les appels", exact=True, must=False, tries=2)


def conversation():
    """Gemini leads and guesses the caller's words in Spanish; Groq writes them again from the sound. Then the assistant answers by itself, the second time only."""
    settings("Résumé par IA", must=False); key("gsk_test0000000000000000"); time.sleep(5); settings("Assistant"); shot("conversation-page")
    open("live", "w").close(); os.path.exists(LOG) and subprocess.run(["sudo", "truncate", "-s", "0", LOG])
    # On already when the part before this one ran.
    if not saved("assistant"): tap("Proposer l'assistant quand le téléphone sonne", wait=2)
    settle(); back(2)
    gsm("call 0199004518"); time.sleep(5); tap("Assistant", exact=True, wait=5)
    # The page never rests while somebody talks: touched where it is, until the app says that it was.
    for i in range(16):
        sh(f"input tap 540 {(990, 950, 1030, 910)[i % 4]}"); time.sleep(1.5)
        if "heard ASSISTANT" in sh(f"cat /data/data/{PKG}/files/journal.txt"): break
    else: problems.append("the answer to the question was never taken")
    for i in range(3):
        time.sleep(3); shot(f"conversation-{i}")
    sh("input tap 864 2070"); time.sleep(4); shot("conversation-listen"); sh("input tap 864 2070"); time.sleep(3); shot("conversation-quiet")
    heard = logs(" sound: ").split("listening in", 1)[-1]; print("  listening:\n" + "\n".join(l for l in logs().splitlines() if "listening in" in l or "own sound" in l or "call volume" in l)[-2500:])
    if "listening in: true" not in logs() or "listening in: false" not in logs(): problems.append("listening in did not follow the button")
    if "own sound: stopped" not in logs().rsplit("listening in: false", 1)[-1]: problems.append("the sound went on after listening in")
    gsm("cancel 0199004518"); time.sleep(12); shot("conversation-end")
    log = [json.loads(l) for l in open(LOG).read().splitlines()] if os.path.exists(LOG) else []
    print("  live:", [k for k in log if "live" in k]); print("  written:", [k.get("asked") for k in log if "asked" in k][:4])
    if not any("prompt" in k.get("asked", {}) for k in log):
        problems.append("the words were not written again from the sound")
    settings("Assistant"); reach("J'ai pas compris", exact=False, wait=3, must=False); shot("conversation-summary")

    # By itself: unknown numbers, from their second call on.
    settings("Assistant"); reach("Les appels de qui", wait=1.5); shot("auto-who"); tap("Tous les numéros inconnus", exact=True, wait=1.5)
    reach("À quel appel", wait=1.5); shot("auto-count"); tap("À partir du deuxième", exact=True, wait=1.5); reach("Laisse d'abord sonner", wait=1.5); shot("auto-after"); sh("input keyevent 4"); time.sleep(1); shot("auto-page")
    settle(); back(2)
    kept = 0
    for n in (1, 2, 3, 4):
        adb("logcat", "-b", "radio", "-c"); gsm("call 0199004599"); time.sleep(9); shot(f"auto-call-{n}"); taken = active(); print(f"  call {n} taken:", bool(taken)); gsm("cancel 0199004599"); time.sleep(6)
        if n == 1 and taken: problems.append("the first call was taken")
        kept += n > 1 and bool(taken)
        if n > 1 and not taken: print("  modem:", "\n".join(l[:200] for l in adb("logcat", "-b", "radio", "-d").splitlines() if re.search(r"(?i)answer|hangup|accept|reject|callstatechanged|current_?calls|LAST_CALL", l))[-2500:])
    print("  taken by itself:", kept, "of 3")
    if text_answers(sh(f"cat /data/data/{PKG}/files/journal.txt")) < 3: problems.append("it did not decide to answer each time")
    if not kept: problems.append("no call was taken by itself")
    text = sh(f"cat /data/data/{PKG}/files/journal.txt"); print("  journal:\n" + "\n".join(l for l in text.splitlines() if "assistant" in l)[-2500:])
    os.remove("live")


def caller(keys=True):
    """An emulator has a line and nobody at its end. What they say after the beep: a voice, #, then 1, another voice and # again, see Desk.kt. Without [keys]: somebody who talks for long."""
    import math, random, struct
    rate = 16000

    def tone(a, b, s): return [int((math.sin(2 * math.pi * a * i / rate) + math.sin(2 * math.pi * b * i / rate)) * 6500) for i in range(int(rate * s))]

    def quiet(s): return [0] * int(rate * s)

    def voice(s, seed):
        r = random.Random(seed); o = []; phase = 0.0
        while len(o) < rate * s:
            n = int(rate * r.uniform(0.12, 0.3)); f = r.uniform(110, 230); g = r.uniform(400, 900)
            for i in range(n):
                phase += 2 * math.pi * f / rate
                o.append(int(sum(math.sin(phase * h) / (1 + ((f * h - g) / 160) ** 2) for h in range(1, 14)) * 5200 * math.sin(math.pi * i / n)))
            o += quiet(r.uniform(0.02, 0.09))
        return o[:int(rate * s)]
    out = quiet(.6) + voice(4, 1) + quiet(.5) + tone(941, 1477, .25) + quiet(2.5) + tone(697, 1209, .25) + quiet(.6) + voice(2.5, 2) + quiet(.4) + tone(941, 1477, .25) + quiet(1) if keys else quiet(.6) + voice(45, 3)
    open("caller.pcm", "wb").write(struct.pack(f"<{len(out)}h", *(max(-32767, min(32767, x)) for x in out)))
    adb("push", "caller.pcm", "/data/local/tmp/caller.pcm")
    sh(f"cp /data/local/tmp/caller.pcm /data/data/{PKG}/files/caller.pcm; chown $(stat -c %u:%g /data/data/{PKG}/files) /data/data/{PKG}/files/caller.pcm; restorecon /data/data/{PKG}/files/caller.pcm")


def until(word, most=30, since=0, but=()):
    """Waits for a line of the logbook that came after the first [since] of them. @param but no need to wait any longer after one of these. @return seconds, None when it never came."""
    t0 = time.time()
    while time.time() - t0 < most:
        l = "\n".join(logs().splitlines()[since:])
        if word in l: return round(time.time() - t0, 1)
        if any(b in l for b in but): return None
        time.sleep(0.6)
    return None


def greeted(number, name):
    """A call the switchboard has to take. The modem of an emulator sometimes refuses to answer: another try then."""
    for _ in range(3):
        n = len(logs().splitlines()); gsm("call " + number)
        if until("desk: now ", 16, n, ("desk: not ", "desk: left to ring", "desk: failed")) is not None: return n
        print("  not taken:\n" + "\n".join(logs().splitlines()[n:])[-1800:]); gsm("cancel " + number); time.sleep(6)
    problems.append(f"{name}: the switchboard did not take the call"); return len(logs().splitlines())


def proven():
    """The app only answers by itself on a phone where its voice was heard. The part "typed" finds that out; without it the test writes it down."""
    known = "assistant_alone" in sh(f"cat /data/data/{PKG}/shared_prefs/settings.xml"); print("  proven:", known)
    if not known: write(assistant_alone=sh("getprop ro.build.fingerprint").strip(), assistant_path="110")


def word(name, lang=""):
    """A text of the app in another language, as it stands in its files."""
    t = open(f"{HERE}/../../app/src/main/res/values{'-' + lang if lang else ''}/strings.xml", encoding="utf-8").read()
    return re.search(rf'<string name="{name}">(.*?)</string>', t, re.S).group(1).replace("\\'", "'").replace('\\"', '"')


def desk_looks():
    """The switchboard in the dark, with large letters, from right to left, and on a phone that lies on its side."""
    def pages(tag, lang="fr"):
        sh(f"am start -n {MAIN} -a io.github.joynix28.dialer.OPEN --es target desk"); time.sleep(3); shot(tag + "-desk")
        if reach(word("desk_plan_n", lang).replace("%1$d", "1"), wait=2, must=False): shot(tag + "-plan"); sh("input swipe 540 1750 540 560 700"); time.sleep(1.2); shot(tag + "-plan-2")
        settle(); back(2)

    def call(tag, number, x=540, y=195):
        # This machine draws a picture in a second or two: time for the first ones, and a caller who is still talking then.
        settle(); back(2); n = greeted(number, tag); until("now RINGING", 40, n); time.sleep(8); shot(tag + "-ringing")
        until("now MESSAGE", 60, n); launch(); time.sleep(2); sh(f"input tap {x} {y}"); time.sleep(7); shot(tag + "-stage"); gsm("cancel " + number); time.sleep(6)
    caller(keys=False)
    sh("cmd uimode night yes"); time.sleep(2); pages("dark"); sh("cmd uimode night no; settings put system font_scale 1.5"); time.sleep(3); pages("large"); call("large", "0199004540")
    sh(f"settings put system font_scale 1.0; cmd locale set-app-locales {PKG} --user 0 --locales ar"); time.sleep(3); pages("arabic", "ar"); call("arabic", "0199004541")
    sh(f"cmd locale set-app-locales {PKG} --user 0 --locales fr-FR; settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(3)
    call("side", "0199004542", 1200, 125)
    n = len(logs().splitlines()); sh(f"am start -n {MAIN} -a io.github.joynix28.dialer.OPEN --es target desk"); time.sleep(3); reach("Essayer comme un appelant", wait=3, must=False); until("rehearsal: RINGING", 40, n); time.sleep(1); shot("side-try")
    sh("settings put system user_rotation 0"); time.sleep(3); settle(); back(2)


def standard():
    """The switchboard: greeted without a ring, then the phone rings; nobody comes and a message is left; refused; picked up; away."""
    proven()
    settings("Standard"); time.sleep(1); shot("desk-off")
    tap("Répondre comme un standard", wait=2); shot("desk-consent"); tap("Activer", exact=True, must=False, wait=3); shot("desk-on")
    if not saved("desk"): problems.append("the switchboard could not be switched on")
    for i in range(3): sh("input swipe 540 1750 540 700 800"); time.sleep(1.2); shot(f"desk-page-{i}")
    settings("Standard"); reach("Accueil 1", wait=2); shot("desk-plan")
    tap("Nom annoncé", exact=True, wait=2); sh("input text 'DRS%sInfo'"); time.sleep(2); shot("desk-name"); tap("Enregistrer", exact=True, wait=2)
    def step(name, tag):
        settings("Standard"); reach("Accueil 1", wait=2); reach(name, exact=True, wait=2); shot("desk-step-" + tag)
    step("Quand", "when"); step("Sonnerie", "ring"); step("Annonce", "told"); step("Message", "message"); sh("input swipe 540 1750 540 760 800"); time.sleep(1.2); shot("desk-step-message-2")
    step("Accueil", "welcome"); reach("Message d'accueil", wait=2.5); shot("desk-sound"); tap("Mon propre texte", exact=True, wait=2.5); shot("desk-words"); tap("Annuler", exact=True, wait=1.5)
    step("Musique et attente", "wait"); reach("Musique d'attente", wait=2.5); shot("desk-music"); tap("Lire", exact=True, must=False, wait=3); shot("desk-music-on")
    step("Qui", "who"); reach("Sauf", wait=2); shot("desk-except"); tap("Ajouter", exact=True, wait=2); shot("desk-add"); tap("Une plage de numéros", exact=True, wait=2); sh("input text 0141000000"); time.sleep(1.5); tap("Suivant", exact=True, wait=2); shot("desk-range"); sh("input keyevent 123; input keyevent 67; input text 9"); time.sleep(1.5); tap("Enregistrer", exact=True, must=False, wait=2); shot("desk-range-kept")
    print("  ready:", until("sounds ready", 90), "s |", sh(f"ls -la /data/data/{PKG}/files/desk | tail -20"))
    # As a caller, on this phone.
    n = len(logs().splitlines()); settings("Standard"); reach("Essayer comme un appelant", wait=4); tap("Allow", must=False, tries=1); tap("While using", must=False, tries=1); shot("desk-try-0")
    for i, w in enumerate(("rehearsal: PAUSE", "rehearsal: RINGING", "rehearsal: AWAY", "rehearsal: MESSAGE")): print("  ", w, until(w, 40, n)); time.sleep(0.8); shot(f"desk-try-{i + 1}")
    sh("input tap 540 2050"); time.sleep(1); shot("desk-try-key"); print("  ", "over", until("rehearsal: OVER", 40, n)); time.sleep(1); shot("desk-try-end"); sh("input keyevent 4"); time.sleep(1)

    desk_calls()
    desk_looks()
    settings("Standard"); tap("Répondre comme un standard", wait=2)
    if saved("desk"): problems.append("the switchboard could not be switched off")


def keyboard():
    """The written mode with the keyboard open and away: the same screen, only the field moves. Filmed, to see what happens in between."""
    proven(); write(text_call="true"); settle(); back(2)
    gsm("call 0199004560"); time.sleep(6); slide(must=False)
    if not active(): gsm("accept 0199004560")
    time.sleep(4); tap("Parler en texte", exact=True, wait=3); tap("Allow", must=False, tries=1); tap("Autoriser", must=False, tries=1); time.sleep(9); shot("keys-open")
    for t in ("Bonjour", "Je vous entends bien", "Un instant"): slowly(t, "keys-typed"); time.sleep(5)
    shot("keys-lines"); sh("input keyevent 4"); time.sleep(3); shot("keys-away")
    film = subprocess.Popen(["adb", "shell", "screenrecord --time-limit 16 --size 540x1200 --bit-rate 6000000 /data/local/tmp/keys.mp4"]); time.sleep(2.5)
    sh("input tap 540 1900"); time.sleep(4); sh("input keyevent 4"); time.sleep(4); sh("input tap 540 1900"); film.wait(); time.sleep(1); adb("pull", "/data/local/tmp/keys.mp4", f"{OUT}/keys.mp4"); shot("keys-again")
    gsm("cancel 0199004560"); time.sleep(4)


def far_ring():
    """The ringtone played by the part that holds the line, when the app's own is not heard: the line has to live on."""
    proven(); caller(); write(desk="true", desk_consent_seen="true", desk_plans="id=1&business=DRS+Info&ring=15"); print("  ready:", until("sounds ready", 120)); settle(); back(2)
    sh(f"touch /data/data/{PKG}/files/ring-far; chmod 666 /data/data/{PKG}/files/ring-far")
    n = greeted("0199004570", "rings from afar"); print("  rings:", until("now RINGING", 40, n)); print("  by itself:", until("the line rings by itself", 20, n)); time.sleep(3); shot("far-ringing"); print("  told:", until("now AWAY", 40, n), "| message:", until("now AGAIN", 40, n)); time.sleep(2); gsm("cancel 0199004570"); time.sleep(7)
    j = "\n".join(logs().splitlines()[n:]); print("  from afar:\n" + "\n".join(l for l in j.splitlines() if re.search(r" !?(desk|ring): ", l))[-4000:])
    if "the line rings by itself" not in j or "playing=true" not in j: problems.append("the line did not ring by itself")
    if "the line was lost" in j or "now AGAIN" not in j: problems.append("the line did not live on while it rang by itself")
    sh(f"rm -f /data/data/{PKG}/files/ring-far")


def wishes():
    """What the user may change: pages walked through and saved; the switchboard after a while, by turns, with other keys; and a sound for somebody put on hold."""
    proven(); caller(keys=False); write(desk="true", desk_consent_seen="true", desk_plans="id=1&business=DRS+Info")
    plan = lambda: sh(f"grep desk_plans /data/data/{PKG}/shared_prefs/settings.xml").strip()

    def wants(what, name):
        time.sleep(1); t = plan()
        if what not in t: problems.append(f"{name}: not kept, {t[-300:]}")

    def step(*names):
        settings("Standard"); reach("Accueil 1", wait=2)
        for n in names: reach(n, exact=True, wait=2)
    settings("Standard"); reach("Accueil 1", wait=2); shot("wish-path"); sh("input swipe 540 1750 540 760 800"); time.sleep(1.2); shot("wish-path-2")
    step("Accueil", "Message d'accueil"); shot("wish-sound"); reach("Ajouter un son à la suite", exact=True, wait=2.5); shot("wish-more"); tap("Mon propre texte", exact=True, wait=2.5); sh("input text 'Merci'"); time.sleep(1.5); tap("Enregistrer", exact=True, wait=2.5); wants("s.WELCOME.fr.2=w%3AMerci", "a sound after another")
    reach("Nombre de fois", wait=1.5); tap("3", exact=True, wait=2); wants("p.WELCOME=3%3A1000%3A0", "three times"); shot("wish-times"); reach("Silence entre deux", wait=1.5); shot("wish-between"); reach("Autre durée…", exact=True, wait=2.5); shot("wish-by-hand"); sh("input keyevent 4"); time.sleep(1); sh("input keyevent 4"); time.sleep(1)
    step("Musique et attente", "Musique d'attente"); shot("wish-music"); tap("Canon, Pachelbel", exact=True, wait=2); tap("Calme", exact=True, wait=2); wants("s.MUSIC.3=t%3Aglow", "three pieces"); reach("Dans le désordre", wait=1.5); wants("shuffle=true", "in random order"); shot("wish-music-2")
    step("Musique et attente"); shot("wish-wait"); reach("Attendre avant de sonner", wait=1.5); shot("wish-pause"); reach("Autre durée…", exact=True, wait=2.5); shot("wish-pause-hand"); sh("input keyevent 4; input keyevent 4"); time.sleep(1.5)
    step("Sonnerie"); shot("wish-ring"); reach("Rythme de la sonnerie", wait=1.5); shot("wish-beat"); tap("15 s, puis 15 s de silence", exact=True, must=False, wait=2); wants("burst=15", "by turns")
    step("Message"); shot("wish-message"); reach("Réécouter", exact=True, wait=1.5); shot("wish-key"); tap("Touche 2", exact=True, wait=2); wants("press=%2312", "a key to hear it"); shot("wish-message-2")
    settings("Standard"); reach("Voix du téléphone", exact=True, wait=5); shot("wish-voice"); sh("input swipe 540 1750 540 760 800"); time.sleep(1); shot("wish-voice-2"); tap("Lire", exact=True, must=False, wait=3)
    settings("Standard"); reach("Mise en attente", exact=True, wait=2); shot("wish-hold"); print("  ready:", until("sounds ready", 60))

    # It rings as usual first; then by turns, and somebody would rather leave a message, hears it, and begins again.
    write(desk_plans="id=1&business=DRS+Info&after=6&pause=2000&ring=60&burst=4&rest=4&hold=5&press=%23130"); settle(); back(2)
    press = lambda k: sh(f"log -t ImsPhoneCallTracker '[0] onCallSessionDtmfReceived digit={k}'")
    said = lambda: "\n".join(logs().splitlines()[n:])
    n = len(logs().splitlines()); gsm("call 0199004550"); time.sleep(4); shot("wish-first")
    if "RINGING" not in said() or "now WELCOME" in said(): problems.append("it did not ring as usual first")
    print("  answers:", until("nobody came, the switchboard answers", 15, n), "| welcome:", until("now WELCOME", 15, n), "| rings:", until("now RINGING", 40, n)); time.sleep(14)
    if said().count("over an open line") < 2: problems.append("the phone did not ring by turns")
    shot("wish-turns"); press("0"); a = until("now AWAY", 5, n); until("now MESSAGE", 30, n); time.sleep(4); press("#"); b = until("now AGAIN", 5, n); time.sleep(2.5); press("3"); c = until("now HEAR", 5, n); shot("wish-hear"); time.sleep(3); press("1"); time.sleep(2); d = said().count("now BEEP") == 2
    print("  did not wait:", a, "| ended:", b, "| heard again:", c, "| begun again:", d)
    if None in (a, b, c) or not d: problems.append("the keys of the user's choice did not all work")
    gsm("cancel 0199004550"); time.sleep(8); print("  wishes:\n" + "\n".join(l for l in said().splitlines() if re.search(r" !?(desk|ring|call): ", l))[-5000:])

    # Put on hold in the middle of an ordinary call.
    write(desk="false", hold_sound="true"); print("  ready:", until("sounds ready", 60)); settle(); back(2)
    n = len(logs().splitlines()); gsm("call 0199004551"); time.sleep(6); sh("input swipe 155 2166 1030 2166 450"); print("  active:", until(" ACTIVE", 15, n)); time.sleep(4); shot("wish-call"); tap("Attente", exact=True, wait=1); on = until("hold: on the line after", 15, n, ("left to the network",)); time.sleep(4); shot("wish-held")
    print("  held:", on, "| telecom:", " ".join(re.findall(r"\b(?:ACTIVE|ON_HOLD)\b", sh("dumpsys telecom | grep -m3 -E 'state|ACTIVE|ON_HOLD'")))[:80])
    if on is None: problems.append("the line was not taken for somebody on hold")
    tap("Attente", exact=True, wait=3); shot("wish-back"); m = sh("dumpsys audio | grep -i -m1 'mic mute'").strip()
    if "taken up again" not in said() or "hold: closed" not in said(): problems.append("the call was not taken up again")
    print("  mic:", m[:120]); tap("Attente", exact=True, wait=1); until("hold: on the line after", 15, len(logs().splitlines()) - 3); time.sleep(2); gsm("cancel 0199004551"); time.sleep(6); shot("wish-over")
    # Without Shizuku: the network does it.
    sh("pkill -f shizuku_server"); time.sleep(2); n = len(logs().splitlines()); gsm("call 0199004552"); time.sleep(6); sh("input swipe 155 2166 1030 2166 450"); until(" ACTIVE", 15, n); time.sleep(3); tap("Attente", exact=True, wait=5); shot("wish-network")
    if "left to the network" not in said(): problems.append("nobody held the call without Shizuku")
    gsm("cancel 0199004552"); time.sleep(5); print("  on hold:\n" + "\n".join(l for l in said().splitlines() if re.search(r" !?(hold|call|sound|desk): ", l))[-3500:]); print("  journal:\n" + journal(" hold")[-2500:])


def desk_calls():
    """The calls themselves. Alone ("[appels]" in the message of a commit) the settings are written down first."""
    proven()
    if not saved("desk"): n = len(logs().splitlines()); write(desk="true", desk_consent_seen="true", desk_plans="id=1&business=DRS+Info&ring=20"); print("  ready:", until("sounds ready", 120, n))
    # Nobody comes: greeted, rung, told, and the message is begun again with the keys.
    caller(); settle(); launch(); back(2); sh("input keyevent 3"); time.sleep(1)
    n = greeted("0199004530", "message"); time.sleep(1.5); shot("desk-call-quiet"); sh("cmd statusbar expand-notifications"); time.sleep(2); shot("desk-call-shade"); sh("cmd statusbar collapse"); time.sleep(1)
    if "WELCOME, in en" in "\n".join(logs().splitlines()[n:]): problems.append("without a screen the app speaks the language of the phone, not its own")
    print("  rings:", until("now RINGING", 40, n)); time.sleep(2.5); shot("desk-ringing"); print("  ", sh("dumpsys audio | grep -A12 'STREAM_RING:' | head -8").strip()[:600]); print("  mode:", " ".join(re.findall(r"- (?:Requested|Actual) mode = \w+", sh("dumpsys audio | grep -i mode | head -30"))))
    print("  told:", until("now AWAY", 30, n)); time.sleep(1.5); shot("desk-told"); print("  message:", until("now MESSAGE", 30, n)); time.sleep(1.5); launch(); time.sleep(1); shot("desk-bar"); sh("input tap 540 195"); time.sleep(2.5); shot("desk-stage")
    print("  again:", until("now AGAIN", 30, n), "| over:", until("message kept", 60, n)); time.sleep(4); shot("desk-over"); sh("cmd statusbar expand-notifications"); time.sleep(2); shot("desk-message"); tap("Écouter", exact=True, must=False, wait=1.5); shot("desk-message-playing"); time.sleep(4); sh("cmd statusbar collapse"); time.sleep(1)
    j = "\n".join(logs().splitlines()[n:]); print("  call:\n" + "\n".join(l for l in j.splitlines() if re.search(r" !?(desk|ring|sound|call): ", l))[-7000:])
    for w in ("now WELCOME", "now PAUSE", "now RINGING", "now AWAY", "now BEEP", "now MESSAGE", "now AGAIN", "now BYE", "message kept", "the ringtone comes out of 2"):
        if w not in j: problems.append(f"switchboard: « {w} » never happened")
    if j.count("now MESSAGE") < 2: problems.append("the key 1 did not begin the message again")
    if not 0 <= j.find("now RINGING") < j.find(" ring: "): problems.append("the phone rang before the welcome was over")
    settings("Standard"); time.sleep(1); shot("desk-page-new"); reach("Messages vocaux", wait=2.5); shot("desk-messages"); tap("01 99 00 45 30", exact=True, must=False, wait=2); shot("desk-messages-open")
    # The message is shown with its call too, and played from there.
    tab("Appels", must=False); time.sleep(2); shot("desk-recents"); tap("01 99 00 45 30", exact=True, must=False, wait=2); shot("desk-recents-open"); tap("Écouter le message", exact=True, wait=3); shot("desk-recents-play")

    # Declined, then picked up.
    settle(); back(2); n = greeted("0199004531", "declined"); until("now RINGING", 40, n); time.sleep(4)
    # By its place: finding it by its name takes a slow emulator longer than the phone rings.
    sh("input tap 214 1845"); time.sleep(2.5); shot("desk-declined")
    if until("now BUSY", 8, n) is None: problems.append("declining did not send the caller to the message")
    # The key arrives by its name only, as on many networks: written by the phone in its own log. First it skips the announcement, then it ends the message.
    press = lambda k: sh(f"log -t ImsPhoneCallTracker '[0] onCallSessionDtmfReceived digit={k}'")
    time.sleep(1.5); press("#"); a = until("now BEEP", 5, n); until("now MESSAGE", 6, n); time.sleep(2.5); press("#"); b = until("now AGAIN", 5, n)
    print("  a key by its name: announcement skipped", a, "| message ended", b)
    if a is None or b is None: problems.append("a key that comes by its name did nothing")
    gsm("cancel 0199004531"); time.sleep(6)
    n = greeted("0199004532", "picked up"); until("now RINGING", 40, n); time.sleep(4); sh("input swipe 155 2166 1030 2166 450"); time.sleep(3); shot("desk-picked"); time.sleep(3); shot("desk-picked-2")
    j = "\n".join(logs().splitlines()[n:])
    if "the user comes in during RINGING" not in j or not active(): problems.append("the call was not handed over")
    print("  mode:", " ".join(re.findall(r"- (?:Requested|Actual) mode = \w+", sh("dumpsys audio | grep -i mode | head -30"))), "| mic:", sh("dumpsys audio | grep -m1 -i 'mic mute'").strip()[:160]); print("  picked up:\n" + "\n".join(l for l in j.splitlines() if re.search(r" !?(desk|ring|sound|call): ", l))[-3500:])
    gsm("cancel 0199004532"); time.sleep(6)
    # During the welcome, from the notification.
    sh("input keyevent 3"); n = greeted("0199004533", "from the notification"); sh("cmd statusbar expand-notifications"); time.sleep(2); shot("desk-shade-quiet"); sh("input tap 770 855"); time.sleep(4); shot("desk-from-shade")
    if "the user comes in during" not in "\n".join(logs().splitlines()[n:]): problems.append("the notification did not hand the call over")
    gsm("cancel 0199004533"); time.sleep(6)
    # Away: nothing rings.
    settings("Standard"); tap("Absent", exact=True, wait=2); shot("desk-away"); settle(); back(2); n = greeted("0199004534", "away"); print("  message:", until("now MESSAGE", 40, n)); gsm("cancel 0199004534"); time.sleep(8); shot("desk-away-after")
    j = "\n".join(logs().splitlines()[n:])
    if "now RINGING" in j or "now AWAY" not in j: problems.append("away: the phone rang, or nobody was told")
    settings("Standard"); tap("Présent", exact=True, wait=2)
    said = lambda: "\n".join(logs().splitlines()[n:])
    # Somebody else calls while the first one is being welcomed: that one rings at once, and the first one goes on.
    settle(); back(2); n = greeted("0199004537", "first of two"); gsm("call 0199004538"); time.sleep(5); shot("desk-second")
    # The modem of some emulators says yes and does nothing.
    two = "2 in all" in said()
    if two and ("left to ring: another call is going on" not in said() or "over an open line" not in said()): problems.append("the second caller did not ring")
    # Two that ring would change places under the finger: the first one keeps the music until the other one is gone.
    print("  the first one could ring:", until("now RINGING", 40, n)); time.sleep(5); shot("desk-second-both"); early = "1 RINGING" in re.sub(r"call: \d+ RINGING, \d+ RINGING", "1 RINGING", said()); gsm("cancel 0199004538"); time.sleep(5); shot("desk-second-gone")
    if two and early: problems.append("two callers rang at once")
    print("  the first one goes on:", until("now AWAY", 60, n)); time.sleep(1); print("  two callers:\n" + "\n".join(l for l in said().splitlines() if re.search(r" !?(desk|ring|call): ", l))[-3500:]); gsm("cancel 0199004537"); time.sleep(6)
    # The second one is answered: the first one is let go, and the user talks.
    n = greeted("0199004539", "left for another"); gsm("call 0199004540"); time.sleep(7); sh("input swipe 155 2166 1030 2166 450"); time.sleep(6); shot("desk-second-taken")
    if two and ("left for another call" not in said() or not active()): problems.append("the second caller could not be answered")
    print("  the second one taken:\n" + "\n".join(l for l in said().splitlines() if re.search(r" !?(desk|ring|call): ", l))[-2500:]); gsm("cancel 0199004540"); gsm("cancel 0199004539"); time.sleep(6)
    # In a pocket, locked with a code, as a phone mostly is: dark while the caller is welcomed, then it wakes up to ring and is answered above the lock.
    settle(); back(2); print("  lock:", sh("locksettings set-pin 1234").strip()); sh("svc power stayon false; input keyevent 223"); time.sleep(4)
    n = greeted("0199004536", "locked"); lit = "mWakefulness=Awake" in sh("dumpsys power | grep mWakefulness=")
    if lit and "now RINGING" not in said(): problems.append("locked: the screen came on before the phone had to ring")
    print("  rings:", until("now RINGING", 40, n)); time.sleep(6); shot("desk-locked")
    if "mWakefulness=Awake" not in sh("dumpsys power | grep mWakefulness="): problems.append("locked: the screen stays off although the phone rings")
    sh("input swipe 155 2166 1030 2166 450"); time.sleep(4); shot("desk-locked-answered")
    if "the user comes in during RINGING" not in said(): problems.append("locked: the call could not be answered")
    print("  locked:\n" + "\n".join(l for l in said().splitlines() if re.search(r" !?(desk|ring|call|screen): ", l))[-2500:])
    gsm("cancel 0199004536"); time.sleep(5); sh("input keyevent 224; locksettings clear --old 1234; svc power stayon true; wm dismiss-keyguard"); time.sleep(1); back(); time.sleep(2)
    settings("Widgets", must=False); shot("desk-widgets"); reach("Messages vocaux", must=False, tries=4, wait=0.5); shot("desk-widgets-2")
    # Help was called a moment ago: it may call back, and has to find a phone that rings.
    write(help_at=sh("date +%s").strip() + "000"); settings("Standard"); time.sleep(1); shot("desk-help-page"); settle(); back(2)
    n = len(logs().splitlines()); gsm("call 0199004535"); time.sleep(9); shot("desk-help")
    if "left to ring: help was called" not in "\n".join(logs().splitlines()[n:]): problems.append("the switchboard stands in the way of help that calls back")
    gsm("cancel 0199004535"); time.sleep(4); write(help_at="0")
    print("  journal:\n" + journal(" desk")[-5000:])
    # What was played and what was kept, to be listened to and measured afterwards.
    os.makedirs(f"{OUT}/desk", exist_ok=True)
    paths = sh(f"ls /data/data/{PKG}/files/desk/*.pcm /data/data/{PKG}/cache/tune1-*.pcm; sqlite3 /data/data/{PKG}/databases/joynix-phone.db 'select path from recordings'").split()
    for f in paths:
        if f.startswith("/"): sh(f"cp '{f}' /data/local/tmp/pull; chmod 644 /data/local/tmp/pull"); adb("pull", "/data/local/tmp/pull", f"{OUT}/desk/" + os.path.basename(f))
    print("  sounds:", len(paths))


def relay():
    """Google is overloaded, as it often is: the next service answers and the user sees nothing of it."""
    settings("Résumé par IA", must=False); key("gsk_test0000000000000000"); time.sleep(5); settings("Résumé par IA", must=False); shot("ai-two"); see("Groq")
    open("busy", "w").close(); os.path.exists(LOG) and subprocess.run(["sudo", "truncate", "-s", "0", LOG])
    settle(); launch(); back()
    gsm("call 0639981241"); time.sleep(6); slide(must=False)
    if not active():
        gsm("accept 0639981241")
    time.sleep(16); gsm("cancel 0639981241"); time.sleep(14); shot("relay-summary")
    log = open(LOG).read()
    print("  refused by Google:", log.count('"busy": true'), "| asked to the other one:", log.count('"service": "groq"'))
    if '"busy": true' not in log or '"heard"' not in log:
        problems.append("the second service was not asked when the first one was overloaded")
    see("Rendez-vous chez le dentiste")
    settings("Résumé par IA", must=False); time.sleep(1); shot("ai-crowded"); see("surchargé"); os.remove("busy")


def assistant():
    settings("Assistant"); time.sleep(2); shot("assistant-page")
    tap("Lire", exact=True, wait=9, must=False); shot("assistant-voice")
    sh("input swipe 540 700 540 1900 300"); time.sleep(1)
    tap("Proposer l'assistant quand le téléphone sonne", wait=2); shot("assistant-on")
    settle(); back(2)
    gsm("call 0199004518"); time.sleep(6); shot("ringing-assistant")
    tap("Assistant", exact=True, wait=1.5); shot("assistant-0")
    tap("L'assistant seul", exact=True, must=False, wait=1)
    for i in range(1, 7):
        time.sleep(1.5); shot(f"assistant-{i}")
        print("   mode:", " ".join(re.findall(r"- (?:Requested|Actual) mode = \w+|mMode\w* *[=:] *\w+", sh("dumpsys audio | grep -i mode | head -30")))[:300])
    print("  in call:", active())
    gsm("cancel 0199004518"); time.sleep(5)
    print("   mode after:", " ".join(re.findall(r"- (?:Requested|Actual) mode = \w+", sh("dumpsys audio | grep -i mode | head -30"))))
    shot("assistant-end")


def report():
    settings(); sh("input swipe 540 1900 540 500 900"); time.sleep(1); sh("input swipe 540 1900 540 500 900"); time.sleep(1)
    tap("Tester ce téléphone", must=False); time.sleep(3)
    text = sh(f"run-as {PKG} cat files/journal.txt 2>/dev/null || cat /data/data/{PKG}/files/journal.txt")
    print("---- journal ----\n" + text)
    open(f"{OUT}/journal.txt", "w").write(text)


def beta():
    """The other app, beside this one: it starts, its voices arrive, and the same tour of the changed voice."""
    apk = os.path.join(os.path.dirname(APK), "telephone-beta.apk")
    if not os.path.exists(apk):
        print("  no beta in this build"); return
    run.PKG = PKG + ".beta"; run.MAIN = MAIN.replace(PKG, run.PKG, 1)
    print(" ", adb("install", "-r", "-g", apk, timeout=240).strip()[-60:], "| both:", sh("pm list packages | grep joynix28").split())
    sh(f"cmd locale set-app-locales {run.PKG} --user 0 --locales fr-FR; cmd role add-role-holder --user 0 android.app.role.DIALER {run.PKG}")
    launch()
    for _ in range(9):
        if not (tap("Suivant", must=False, tries=1) or tap("Plus tard", must=False, tries=1) or tap("Continuer sans Shizuku", must=False, tries=1)):
            break
    tap("Démarrer", must=False)
    # In the other app Shizuku asks again.
    settings("Liaison avancée", must=False); tap("Autoriser", exact=True, must=False, wait=3); tap("Allow all the time", must=False, wait=3); shot("beta-shizuku")
    voice("beta")


def voice(name="voice"):
    """The changed voice: off at first, fetched when asked, tried alone, then in a call, with a recording beside it."""
    # The tab at the bottom has the same name as the page: its description has not.
    settings(); run.reach("Répondre avec :", exact=False, must=False); reach("Voix modifiée", wait=2); shot(f"{name}-page")
    tap("Télécharger les voix", wait=2); shot(f"{name}-fetching")
    for _ in range(40):
        if find("Essayer avec ma voix"):
            break
        time.sleep(3)
    shot(f"{name}-voices")
    if not find("Essayer avec ma voix"):
        problems.append("the voices did not arrive"); return
    tap("Sébastien", exact=True); tap("Essayer avec ma voix", wait=7); shot(f"{name}-working"); time.sleep(20); shot(f"{name}-after")
    see("Essayer avec ma voix")
    print("  voice:", sh("logcat -d -v time | grep -iE 'voicelab|UnsatisfiedLink|libvoicelab' | tail -5").strip()[-700:])
    # In a call. There is no real microphone here: what matters is that every step answers and the line comes back.
    settings(); run.reach("Répondre avec :", exact=False, must=False); reach("Voix modifiée", wait=2); tap("Afficher le bouton pendant les appels", wait=1); shot(f"{name}-on")
    settle(); launch(); back()
    gsm("call 0639981242"); time.sleep(6); slide(must=False)
    if not active():
        gsm("accept 0639981242")
    time.sleep(3); shot(f"{name}-call"); tap("Ma voix", exact=True, wait=2); shot(f"{name}-sheet"); tap("Changer ma voix maintenant", wait=14); shot(f"{name}-changing"); time.sleep(12); shot(f"{name}-changed")
    # A recording beside it: neither may stop the other, and it holds what went over the line.
    back(); before = sh(f"ls /sdcard/Android/data/{run.PKG}/files/recordings | wc -l").strip()
    if tap("Enregistrer", exact=True, must=False, wait=3):
        tap("J'ai compris", exact=True, must=False, tries=1)
        time.sleep(9); shot(f"{name}-recording"); see("Sébastien")
        print("  recorder:", sh("logcat -d -v time | grep -E 'Callrec' | grep -iE 'AUDIBLE|SILENT|INIT_FAIL|opened|ear' | tail -8").strip()[-900:])
        tap("Enregistrer", exact=True, must=False, wait=3)
        print("  files:", before, ">", sh(f"ls /sdcard/Android/data/{run.PKG}/files/recordings | wc -l").strip())
    print("  mode in the call:", sh("dumpsys audio | grep -m2 -i 'mode = \\|muted'").strip()[:200])
    gsm("cancel 0639981242"); time.sleep(4); shot(f"{name}-over")
    print("  mode after:", sh("dumpsys audio | grep -m1 'Actual mode'").strip()[:120], "| mic muted:", sh("dumpsys audio | grep -m1 -i 'mic mute'").strip()[:120])
    # Before anybody answers: the voice is got ready, listened to, and in place at the first word.
    settle(); back()
    # The machine at the other end answers by itself after a few seconds: no time to read the screen between two touches.
    w, h = (int(x) for x in re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])
    print(" ", sh(f"am start -a android.intent.action.CALL -d tel:0639981243; sleep 2.5; input tap {int(w * .46)} {int(h * .548)}; sleep 1.2; input tap {w // 2} {int(h * .686)}; sleep 0.8").strip()[-100:]); shot(f"{name}-early")
    print("  while it rings:", sh("dumpsys telecom | grep -m1 -o 'state=[A-Z]*'").strip(), "|", sh("dumpsys audio | grep -m1 -i 'mic mute'").strip()[:120])
    time.sleep(12); shot(f"{name}-answered")
    # Often answered before the second touch on a slow machine: said, not counted as a fault.
    print("  ready before the answer:", bool(find("Reprendre ma voix")))
    tap("Je n'entends plus l'autre", must=False, wait=2) or tap("J'entends l'autre en double", must=False, wait=2); shot(f"{name}-other")
    back(); tap("Muet", must=False, wait=2); shot(f"{name}-mute")
    # A call made from here is not in the modem's list: hung up like a person does.
    gsm("cancel 0639981243"); sh("input keyevent 6; sleep 1; input keyevent 224; wm dismiss-keyguard"); time.sleep(4); shot(f"{name}-over-2")
    print("  mode after:", sh("dumpsys audio | grep -m1 'Actual mode'").strip()[:120], "| mic muted:", sh("dumpsys audio | grep -m1 -i 'mic mute'").strip()[:120])
    text = sh(f"cat /data/data/{run.PKG}/files/journal.txt"); print("  journal:\n" + "\n".join(l for l in text.splitlines() if " voice" in l or "way " in l or "boost" in l)[-3500:])
    print("  library:", sh(f"dumpsys package {run.PKG} | grep -i primaryCpuAbi").strip(), "| dead:", run.PKG not in sh("ps -A -o NAME"))


def slip():
    """Recording by itself: stopped at once, nothing is kept; stopped later, the file is there."""
    settings(); tap("Enregistrement automatique", wait=2, lowest=True); tap("Tous les appels", exact=True, wait=2)
    tap("J'ai compris", exact=True, must=False, tries=1); shot("slip-settings"); reach("Annuler si j'arrête vite", must=False, wait=1); shot("slip-choice")
    tap("10 s", exact=True, must=False, tries=2)
    where = f"/sdcard/Android/data/{run.PKG}/files/recordings"
    spot = None
    for seconds, kept in ((0, 0), (12, 1)):
        settle(); sh("input keyevent 6; sleep 1; input keyevent 224; wm dismiss-keyguard"); launch(); back(); sh("input keyevent 3"); time.sleep(1)
        before = int(sh(f"ls {where} 2>/dev/null | wc -l").strip() or 0)
        gsm("call 0639981244"); time.sleep(6); slide(must=False)
        if not active():
            gsm("accept 0639981244")
        if spot is None:
            # Where the button is: learnt in a call that does not count, reading the screen takes longer than the delay.
            time.sleep(3); spot = find("Enregistrer", exact=True); shot("slip-learn")
            gsm("cancel 0639981244"); sh("input keyevent 6; sleep 1; input keyevent 224; wm dismiss-keyguard"); time.sleep(5)
            before = int(sh(f"ls {where} 2>/dev/null | wc -l").strip() or 0)
            gsm("call 0639981244"); time.sleep(6); gsm("accept 0639981244")
        if not spot:
            problems.append("no button to stop the recording"); return
        # The call screen of this slow machine takes a few seconds to follow.
        for _ in range(20):
            if active(): break
            time.sleep(0.5)
        time.sleep(5 + seconds); sh(f"input tap {spot[0]} {spot[1]}"); time.sleep(3); shot(f"slip-{seconds}"); time.sleep(5)
        gsm("cancel 0639981244"); sh("input keyevent 6; sleep 1; input keyevent 224; wm dismiss-keyguard"); time.sleep(3)
        after = int(sh(f"ls {where} 2>/dev/null | wc -l").strip() or 0)
        print(f"  stopped after about {5 + seconds} s: files {before} > {after}")
        if after - before != kept:
            problems.append(f"recording stopped after about {5 + seconds} s: {after - before} file kept instead of {kept}")
    print("  journal:", [l for l in sh(f"cat /data/data/{run.PKG}/files/journal.txt").splitlines() if "taken back" in l][-3:])
    settings(); tap("Enregistrement automatique", wait=2, lowest=True, must=False); tap("Quand je touche Enregistrer", exact=True, must=False, tries=2)


def root_link():
    """The rooted phone: the same service, started by su. The app may not run this machine's su: this test does it, with the same words."""
    settle(); sh("pkill -f shizuku; pkill -f :recorder; pkill -f moe.shizuku"); time.sleep(2); print("  shizuku gone:", not sh("ps -A -o NAME | grep shizuku_server").strip())
    launch(); apk = sh(f"pm path {run.PKG}").strip().split("\n")[0].replace("package:", "")
    line = f"CLASSPATH={apk} exec app_process /system/bin --nice-name={run.PKG}:root dev.lyo.callrec.userservice.RootMain {run.PKG}"
    held = subprocess.Popen(["adb", "shell", f"su 2000 sh -c '{line}' 2>&1"], stdin=subprocess.PIPE, stdout=open(f"{OUT}/root.txt", "w"))
    time.sleep(9); print("  it says:", open(f"{OUT}/root.txt").read().strip()[-300:]); print("  runs as:", sh("ps -A -o USER,NAME | grep ':root'").strip())
    settings("Liaison avancée", must=False); reach("Utiliser le root au lieu de Shizuku", wait=4, must=False); shot("root-page"); see("Le root marche : pas besoin de Shizuku")
    launch(); back(); gsm("call 0639981245"); time.sleep(6); slide(must=False)
    if not active():
        gsm("accept 0639981245")
    time.sleep(3); tap("Enregistrer", exact=True, must=False, wait=2); tap("J'ai compris", exact=True, must=False, tries=1); time.sleep(8); shot("root-recording"); see("Enregistrement")
    print("  recorder:", sh("logcat -d -v time | grep -E 'Callrec' | grep -iE 'AUDIBLE|SILENT|INIT_FAIL|Dual|root' | tail -6").strip()[-900:])
    tap("Enregistrer", exact=True, must=False, wait=3)
    if find("Ma voix", exact=True):
        tap("Ma voix", exact=True, wait=2); tap("Changer ma voix maintenant", wait=14, must=False); shot("root-voice")
    gsm("cancel 0639981245"); sh("input keyevent 6; sleep 1; input keyevent 224; wm dismiss-keyguard"); time.sleep(4)
    print("  journal:\n" + "\n".join(l for l in sh(f"cat /data/data/{run.PKG}/files/journal.txt").splitlines() if " root" in l or "way " in l or " voice" in l)[-1500:])
    held.stdin.close(); time.sleep(4); print("  ends with the app:", not sh("ps -A -o NAME | grep ':root'").strip())


def kept(word="kept:"):
    """What the logbook says of the last recording."""
    return (logs(word).splitlines() or [""])[-1]


def own_link():
    """The app in place of Shizuku: paired like a person does it, with the code typed in the notification."""
    sh("settings put global development_settings_enabled 1; svc wifi enable; appops set " + PKG + " POST_NOTIFICATION allow"); time.sleep(6)
    print("  wifi:", sh("dumpsys wifi | grep -m1 'mWifiInfo SSID'").strip()[:90])
    settings("Liaison avancée"); time.sleep(2); shot("own-choice"); reach("Préparer la liaison sans Shizuku", wait=3); shot("own-steps")
    # The switch is in the settings of Android, which ask whether this network is trusted.
    sh("settings put global adb_wifi_enabled 1"); time.sleep(3); shot("own-network")
    tap("Always allow on this network", must=False, wait=0.6, tries=1); tap("Allow", exact=True, must=False, wait=2, tries=2); time.sleep(2)
    print("  wireless debugging:", sh("settings get global adb_wifi_enabled").strip(), sh("getprop service.adb.tls.port").strip())
    launch(); time.sleep(2); shot("own-ready"); reach("Associer", wait=4); shot("own-android")
    for name in ("Wireless debugging", "Pair device with pairing code"):
        if name == "Pair device with pairing code" and find(name): pass
        reach(name, wait=3, must=False)
    shot("own-code"); text = " ".join(n.get("text", "") for n in tree())
    code = re.search(r"\b(\d{6})\b", text)
    if not code: problems.append("Android showed no pairing code: " + text[:300]); return
    time.sleep(3); sh("cmd statusbar expand-notifications"); time.sleep(2.5); shot("own-notification")
    if tap("Taper le code", must=False, wait=1.5):
        sh("input text " + code.group(1)); time.sleep(0.8); shot("own-typed"); sh("input keyevent 66"); time.sleep(12)
    shot("own-paired"); see("L'appli fonctionne toute seule"); sh("cmd statusbar collapse")
    settings("Liaison avancée"); time.sleep(4); reach("Réglages de la liaison", wait=4, must=False); shot("own-works")
    alive = sh("ps -A -o USER,NAME | grep phone:link").strip(); print("  process:", alive)
    # Root here: the debugging of this machine runs as such for the needs of the test.
    if "phone:link" not in alive: problems.append("the link of the app does not run"); print(logs("link")[-3000:]); print(sh("logcat -d -v time | grep -iE 'OwnLink|AdbManager|Callrec' | tail -30")); return
    see("L'appli fonctionne toute seule")
    # Without the app, then without Wi-Fi.
    sh(f"am force-stop {PKG}"); time.sleep(3); launch(); time.sleep(8); print("  after the app was stopped:", sh("ps -A -o USER,NAME | grep phone:link").strip(), "|", logs("link").splitlines()[-2:])
    settings("Liaison avancée"); time.sleep(3); shot("own-again")
    record_one("0639981248", "own-recording")
    print("  recorder:", kept())
    # The emulator falls silent on one side now and then: what counts is that both were opened.
    if "Dual" not in kept(): problems.append("no two voices through the link of the app: " + kept())


def record_one(number, name):
    settle(); launch(); back(); gsm(f"call {number}"); time.sleep(6); slide(must=False)
    if not active(): gsm(f"accept {number}")
    time.sleep(3); tap("Enregistrer", exact=True, must=False, wait=2); tap("J'ai compris", exact=True, must=False, tries=1); time.sleep(12); shot(name)
    gsm(f"cancel {number}"); sh("input keyevent 6; sleep 1; input keyevent 224; wm dismiss-keyguard"); time.sleep(6)


def app_calls():
    """Another app is on the line: noticed, recorded, both sides apart. The other side is a note at 440 Hz."""
    apk = os.path.join(os.path.dirname(APK), "trialcall.apk")
    if not os.path.exists(apk): print("  no trial app in this build"); return
    adb("install", "-r", apk); trial = "io.github.joynix28.trialcall"
    settings("Enregistrement automatique", wait=2); reach("Appels des autres applis", wait=2); shot("apps-page")
    tap("Enregistrer WhatsApp", wait=2); tap("J'ai compris", exact=True, must=False, tries=2, wait=2); tap("Allow", exact=True, must=False, tries=1); reach("Tous les enregistrer", wait=6); shot("apps-on")
    print("  ready:", logs(" apps").splitlines()[-3:]); see("Prêt pour le prochain appel")
    where = f"/sdcard/Android/data/{PKG}/files/recordings"; before = set(sh(f"ls {where}").split())
    sh(f"am start -n {trial}/.Main"); time.sleep(14); sh("cmd statusbar expand-notifications"); time.sleep(2); shot("apps-notification"); sh("cmd statusbar collapse"); time.sleep(4)
    sh(f"am force-stop {trial}"); time.sleep(9)
    new = sorted(set(sh(f"ls {where}").split()) - before); print("  files:", new, "|", kept()); print("  apps:", logs(" apps").splitlines()[-6:])
    if not new: problems.append("the call of another app was not recorded"); print(sh("logcat -d -v time | grep -iE 'Callrec|AppCallTap|AudioPolicy' | tail -30")); return
    adb("pull", f"{where}/{new[-1]}", f"{OUT}/app-call.m4a")
    settings("Enregistrements", must=False); time.sleep(2); shot("apps-list"); see("Trial call")
    # And the question, for those who want to be asked.
    settings("Enregistrement automatique", wait=2); reach("Appels des autres applis", wait=2); tap("Me demander à chaque fois", exact=True, wait=2)
    sh(f"am start -n {trial}/.Main"); time.sleep(6); shot("apps-question"); sh(f"am force-stop {trial}"); time.sleep(4)
    settings("Enregistrement automatique", wait=2); reach("Appels des autres applis", wait=2); tap("Enregistrer WhatsApp", wait=2); shot("apps-off")


def marks(*a): return subprocess.run(["java", "-jar", "bench.jar", *a], check=True, capture_output=True, text=True).stdout.strip()


def protector():
    """Protector on the same phone: linked by the phone app, its signal in the microphone of another app; and the phone app, which obeys that signal."""
    trial, prot, d = "io.github.joynix28.trialcall", "io.github.joynix28.phone.shield", os.path.dirname(APK)
    subprocess.run(["bash", "-lc", "kotlinc tools/mark/Bench.kt mark/src/main/kotlin/io/github/joynix28/mark/Mark.kt -include-runtime -d bench.jar"], check=True)
    subprocess.run("curl -sSfL -o speech.mp3 https://raw.githubusercontent.com/ggml-org/whisper.cpp/master/samples/jfk.mp3 && ffmpeg -v error -y -stream_loop 4 -i speech.mp3 -ar 16000 -ac 1 -f s16le speech.raw", shell=True, check=True)
    marks("mark", "speech.raw", "marked.raw", "2.5", "54321")
    adb("install", "-r", "-g", f"{d}/trialcall.apk"); print(adb("install", "-r", "-g", f"{d}/protector.apk"))
    def put(app, f, name): sh(f"mkdir -p /sdcard/Android/data/{app}/files"); adb("push", f, f"/data/local/tmp/{name}"); u = sh(f"stat -c %u /data/data/{app}").strip(); sh(f"cp /data/local/tmp/{name} /sdcard/Android/data/{app}/files/{name}; chown {u}:1078 /sdcard/Android/data/{app}/files /sdcard/Android/data/{app}/files/{name}; chmod 660 /sdcard/Android/data/{app}/files/{name}")
    # First the phone app alone: somebody on the line whose voice carries the signal.
    settings("Enregistrement automatique", wait=2); reach("Appels des autres applis", wait=2); tap("Enregistrer WhatsApp", wait=2); tap("J'ai compris", exact=True, must=False, tries=2, wait=2); tap("Allow", exact=True, must=False, tries=1); reach("Tous les enregistrer", wait=6)
    where = f"/sdcard/Android/data/{PKG}/files/recordings"; count = lambda: set(sh(f"ls {where} 2>/dev/null").split())
    for name, f, kept_ in (("plain", "speech.raw", True), ("signal", "marked.raw", False)):
        put(trial, f, "other.raw"); before = count(); sh(f"am start -n {trial}/.Main"); time.sleep(32); sh("cmd statusbar expand-notifications"); time.sleep(2); shot("obey-" + name); sh("cmd statusbar collapse"); sh(f"am force-stop {trial}"); time.sleep(9)
        new = count() - before; print(f"  {name}: files {sorted(new)} |", logs(" recording").splitlines()[-3:])
        if bool(new) != kept_: problems.append(f"{name} voice: {len(new)} file kept")
    settings("Enregistrement automatique", wait=2); reach("Appels des autres applis", wait=2); tap("Enregistrer WhatsApp", wait=2)
    # Then Protector.
    put(prot, "speech.raw", "voice.raw"); sh(f"cmd locale set-app-locales {prot} --user 0 --locales fr-FR"); sh(f"am start -n {prot}/io.github.joynix28.shield.Main --ez on true"); time.sleep(16); shot("prot-on")
    for i in range(6): sh("input swipe 540 1800 540 700 300"); time.sleep(1); shot(f"prot-{i + 2}")
    journal = lambda: sh(f"cat /data/data/{prot}/files/journal.txt"); print(journal()); prot_link(prot, journal)
    sh(f"am start -n {trial}/.Main"); time.sleep(35); sh("cmd statusbar expand-notifications"); time.sleep(2); shot("prot-call"); sh("cmd statusbar collapse")
    adb("pull", f"/sdcard/Android/data/{trial}/files/mic.raw", "mic.raw"); sh(f"am force-stop {trial}"); time.sleep(5); print(journal())
    shutil.copy("mic.raw", f"{OUT}/mic.raw"); said = marks("find", "mic.raw"); print("  what the other app heard:", said)
    # Another phone app makes the calls: Protector does it alone.
    sh("cmd role add-role-holder --user 0 android.app.role.DIALER com.google.android.dialer"); time.sleep(3)
    # Nobody has answered yet: nothing is touched. Then a phone that refuses every way: the microphone is the user's, and it is said so.
    dark = lambda: sh("dumpsys audio | grep -m1 -i 'mic mute'").strip()
    sh(f"touch /sdcard/Android/data/{prot}/files/refuse; chmod 666 /sdcard/Android/data/{prot}/files/refuse"); old = len(journal())
    gsm("call 0639981248"); time.sleep(5); gsm("accept 0639981248"); shutfor = 0; seen = []
    for _ in range(40):
        m = dark(); seen.append(m); shutfor += bool(re.search(r"(?i)(fromApi|FromRestrictions|system)[= ]*true", m)); time.sleep(0.5)
    sh("cmd statusbar expand-notifications"); time.sleep(2); shot("prot-refused"); sh("cmd statusbar collapse"); end = dark(); gsm("cancel 0639981248"); time.sleep(8); sh(f"rm /sdcard/Android/data/{prot}/files/refuse")
    told = journal().splitlines()[-30:]; print("  refused:", "\n    ".join(told)); print("  microphone:", shutfor, "of 40 looks shut, at the end:", end)
    if not any("REFUSED" in l for l in told): problems.append("the refusal was not tried")
    if shutfor > 14: problems.append(f"the microphone was shut {shutfor} times of 40 by a way that does not open")
    if re.search(r"(?i)fromApi[= ]*true", end): problems.append("the microphone stays shut after a refusal")
    sh(f"cmd role add-role-holder --user 0 android.app.role.DIALER {PKG}"); time.sleep(3)
    # The same with an app that calls through an ordinary microphone.
    sh(f"am start -n {trial}/.Main --ei source 1"); time.sleep(25); adb("pull", f"/sdcard/Android/data/{trial}/files/mic.raw", "mic1.raw"); sh(f"am force-stop {trial}"); time.sleep(5); print(journal()[-900:]); print("  through an ordinary microphone:", marks("find", "mic1.raw"))
    if float(said.split("\t")[1]) < 0: problems.append("the signal is not in what the other app hears: " + said); print(sh("logcat -d -v time | grep -E 'Callrec|Shield|AudioPolicy|APM' | tail -60"))


def policy(name):
    """Where Android takes the sound of the call from: the microphone that does not exist would leave the other person in silence."""
    d = sh("dumpsys media.audio_policy"); open(f"{OUT}/policy-{name}.txt", "w").write(d + "\n" + sh("dumpsys audio | head -400"))
    at = d.find("Audio Patches"); lines = d[at:at + 6000].splitlines() if at >= 0 else []
    print(f"  {name}:", " | ".join(re.sub(r"\s+", " ", l).strip() for l in lines if re.search(r"AUDIO_DEVICE|Patch", l))[:1500]); print("   ", sh("dumpsys audio | grep -m3 -iE 'mic mute|actual mode'").strip().replace("\n", " | ")[:300])
    return d


def driver(): ordinary(True)


def ordinary(only=False):
    """An ordinary call made by the phone app, which records it, with Protector on: the user is heard all along, and both get what is theirs."""
    prot, d = "io.github.joynix28.phone.shield", os.path.dirname(APK); inside = f"/data/data/{PKG}/files"; where = f"/sdcard/Android/data/{PKG}/files/recordings"
    guard = lambda what: sh(f"am start-foreground-service -n {prot}/io.github.joynix28.shield.Guard -a {what}"); journal = lambda: sh(f"cat /data/data/{prot}/files/journal.txt"); files = lambda: set(sh(f"ls {where} 2>/dev/null").split())
    own = lambda f: sh(f"chown $(stat -c %u:%g {inside}) {inside}/{f}; restorecon {inside}/{f}")
    def on(): sh(f"cmd locale set-app-locales {prot} --user 0 --locales fr-FR"); sh(f"am start -n {prot}/io.github.joynix28.shield.Main --ez on true"); time.sleep(5)
    def ring(n, wait=5): gsm(f"call {n}"); time.sleep(wait); gsm(f"accept {n}")
    def over(n): gsm(f"cancel {n}"); settle(); time.sleep(7)
    def talking():
        for _ in range(30):
            if " ACTIVE" in "\n".join(logs(" call").splitlines()[-2:]): return
            time.sleep(0.5)
    def notices(name): sh("cmd statusbar expand-notifications"); time.sleep(2); shot(name); sh("cmd statusbar collapse"); time.sleep(1)
    if not os.path.exists("bench.jar"): subprocess.run(["bash", "-lc", "kotlinc tools/mark/Bench.kt mark/src/main/kotlin/io/github/joynix28/mark/Mark.kt -include-runtime -d bench.jar"], check=True)
    if not os.path.exists("speech.raw"): subprocess.run("curl -sSfL -o speech.mp3 https://raw.githubusercontent.com/ggml-org/whisper.cpp/master/samples/jfk.mp3 && ffmpeg -v error -y -stream_loop 4 -i speech.mp3 -ar 16000 -ac 1 -f s16le speech.raw", shell=True, check=True)
    adb("push", "speech.raw", "/data/local/tmp/voice.pcm"); sh(f"cp /data/local/tmp/voice.pcm {inside}/voice.pcm"); own("voice.pcm")
    settings(); tap("Enregistrement automatique", wait=2, lowest=True); tap("Tous les appels", exact=True, wait=2); tap("J'ai compris", exact=True, must=False, tries=1)
    # The glass takes this machine a second for each picture: a phone does not wait for it.
    write(glass_level="OFF", calm="true")
    # As it was: left alone for this call, it has given the line back, and only its rule for other apps is still there.
    old = f"{d}/protector-old.apk"
    if os.path.exists(old):
        adb("uninstall", prot); print(adb("install", "-r", "-g", old)); on(); tap("Activer la protection", wait=14, must=False); shot("old-on")
        ring("0639981251"); talking(); guard("leave"); time.sleep(8); policy("old"); print(journal()[-700:]); over("0639981251"); adb("uninstall", prot)
    print(adb("install", "-r", "-g", f"{d}/protector.apk")); on(); time.sleep(10); print(journal()[-500:])
    if only: strict(own, inside, guard, journal); open(f"{OUT}/protector.txt", "w").write(journal()); return
    # As it has to be.
    sh(f"rm -f {inside}/said.pcm; touch {inside}/said.pcm"); own("said.pcm"); before = files()
    gsm("call 0639981252"); time.sleep(6); notices("ord-ringing"); gsm("accept 0639981252"); talking(); time.sleep(3); shot("ord-begin"); time.sleep(14); policy("signed"); shot("ord-signed")
    if not tap("Voix protégée", exact=True, must=False, wait=2): problems.append("the call does not say that the voice is protected")
    shot("ord-sheet"); back(); notices("ord-notice")
    for n in ("shut", "open"): sh(f"am broadcast -n {PKG}/io.github.joynix28.dialer.telecom.CallActionReceiver -a io.github.joynix28.dialer.MUTE"); time.sleep(5); shot("ord-" + n)
    time.sleep(4); over("0639981252"); shot("ord-over"); policy("after")
    adb("pull", f"{inside}/said.pcm", "said.raw"); shutil.copy("said.raw", f"{OUT}/said.raw"); out = marks("find", "said.raw"); print("  what went to the modem:", out)
    if float(out.split("\t")[1]) < 0: problems.append("the signal is not in what went to the modem: " + out)
    new = files() - before; print("  our own recording:", sorted(new))
    if len(new) != 1: problems.append(f"our own recording: {len(new)} files")
    for f in new:
        adb("pull", f"{where}/{f}", "kept.m4a"); shutil.copy("kept.m4a", f"{OUT}/kept.m4a"); subprocess.run("ffmpeg -v error -y -i kept.m4a -ar 16000 -ac 1 -f s16le kept.raw; ffmpeg -hide_banner -i kept.m4a -af astats=metadata=0 -f null - 2>&1 | grep -E 'Duration|Channel:|RMS level|Peak level'", shell=True); print("  signal in our own recording:", marks("find", "kept.raw"))
    print("  phone app:\n" + "\n".join(l for l in logs().splitlines() if re.search(r" (voice|sound|recording|record|link)", l))[-4500:]); print("  Protector:\n" + journal()[-1800:])
    # The last act of the signed voice: until then the mute button would be about a voice that is no longer there.
    if "over, the mute button" not in logs(" voice"): problems.append("the signed voice did not end"); sh(f"kill -3 $(pidof {PKG})"); time.sleep(4); print(sh("ls -t /data/anr | head -1 | xargs -I{} cat /data/anr/{} | grep -A14 'DefaultDispatcher\\|bridge\\|ear-' | head -150"))
    # They hear nothing: the real microphone at once, and nothing begins again by itself, in this call or the next.
    ring("0639981253"); talking(); time.sleep(9); shot("deaf-before"); guard("deaf"); time.sleep(2.5); policy("deaf"); n = len(logs().splitlines()); shot("deaf-after"); notices("deaf-notice"); time.sleep(9)
    if "signed, way" in "\n".join(logs().splitlines()[n:]): problems.append("the signal began again by itself")
    over("0639981253"); n = len(logs().splitlines()); ring("0639981254"); talking(); time.sleep(7); policy("left"); notices("deaf-next")
    if "signed, way" in "\n".join(logs().splitlines()[n:]): problems.append("the next call was signed though they could not hear")
    guard("protect"); time.sleep(11); shot("deaf-asked"); notices("deaf-asked-notice"); over("0639981254")
    print("  phone app:\n" + "\n".join(l for l in logs().splitlines() if re.search(r" (voice|sound)", l))[-3500:]); print("  Protector:\n" + journal()[-2500:])
    # The last call was one where nobody heard: Protector would leave the next ones alone.
    sh(f"am force-stop {prot}; sed -i '/\"unheard\"/d' /data/data/{prot}/shared_prefs/*.xml"); on(); time.sleep(8)
    strict(own, inside, guard, journal)
    open(f"{OUT}/protector.txt", "w").write(journal())


def strict(own, inside, guard, journal):
    """The driver of recent Snapdragon phones: no capture hears through the usual mute of a call, and a switch of its own takes the microphone
    off the line alone. Which one it is gets known while it rings, and the real microphone stays until the switch is seen to work."""
    mute = lambda: sh(f"am broadcast -n {PKG}/io.github.joynix28.dialer.telecom.CallActionReceiver -a io.github.joynix28.dialer.MUTE")
    voice = lambda n: "\n".join(l for l in logs().splitlines()[n:] if re.search(r" (voice|sound|assistant)", l))
    print("  phone app:", sh(f"dumpsys package {PKG} | grep -m1 versionName").strip())
    # Nothing is known of this phone any more, and the phone app begins again.
    sh(f"am force-stop {PKG}; rm -f {inside}/../shared_prefs/voice_lab.xml; touch {inside}/strict"); own("strict"); sh(f"am start -n {run.MAIN}"); time.sleep(6)
    sh(f"rm -f {inside}/said.pcm; touch {inside}/said.pcm"); own("said.pcm"); n = len(logs().splitlines())
    # Called from here: this machine answers by itself after a moment. Until then the ears are tried, and in the call none is left.
    sh("am start -a android.intent.action.CALL -d tel:0639981255"); time.sleep(1.5); policy("strict-rings"); time.sleep(9); policy("strict-first"); shot("strict-first"); gsm("cancel 0639981255"); settle(); time.sleep(6)
    first = voice(n); print("  called from here:\n" + first[-2600:]); print("  Protector:\n" + journal()[-900:])
    if "ears:" not in first: problems.append("no ear was tried while it rang")
    k = len(logs().splitlines()); gsm("call 0639981256"); time.sleep(5); gsm("accept 0639981256"); time.sleep(1.5); mute(); time.sleep(1); policy("strict-mute"); shot("strict-mute"); time.sleep(2); mute(); time.sleep(15); policy("strict-on"); shot("strict-on")
    gsm("cancel 0639981256"); settle(); time.sleep(6); said = voice(k); print("  first call:\n" + said[-3800:])
    for what in ("the microphone left alone: heard", "the microphone is off the line", "signed, way"):
        if what not in said: problems.append(f"the driver's own switch: no « {what} »")
    adb("pull", f"{inside}/said.pcm", "said.raw"); shutil.copy("said.raw", f"{OUT}/said-strict.raw"); out = marks("find", "said.raw"); print("  what went to the modem:", out)
    if float(out.split("\t")[1]) < 0: problems.append("the signal is not in what went to the modem, by the driver's own switch: " + out)
    # Known from now on: at once.
    k = len(logs().splitlines()); gsm("call 0639981257"); time.sleep(5); gsm("accept 0639981257"); time.sleep(9); policy("strict-again"); shot("strict-again"); gsm("cancel 0639981257"); settle(); time.sleep(6)
    said = voice(k); print("  next call:\n" + said[-2000:])
    if "signed, way" not in said or "left alone" in said: problems.append("the way that was seen to work is not taken at once")
    sh(f"rm -f {inside}/strict"); print("  Protector:\n" + journal()[-1500:])


def prot_link(prot, journal):
    """Its link ended again and again, then a phone app that does not answer: one attempt without an end would hold back all those after it."""
    part = lambda: sh(f"pidof {prot}:link").strip()
    def back_again(was, t, most=70):
        while time.time() - t < most and part() in ("", was): time.sleep(0.5)
        return part() not in ("", was)
    for n in range(4):
        was = part(); sh(f"kill -9 {was}"); t = time.time(); ok = back_again(was, t); print(f"  link of Protector ended: back after {time.time() - t:.1f} s"); time.sleep(4)
        if not ok: problems.append("the link of Protector did not come back"); print(journal()[-1500:]); return
    who = sh(f"pidof {PKG}").strip(); was = part(); sh(f"kill -STOP {who}; kill -9 {was}"); time.sleep(27); sh(f"am start -n {prot}/io.github.joynix28.shield.Main"); time.sleep(2)
    # What is said of the link stands at the top of the page.
    for _ in range(6): sh("input swipe 540 700 540 1900 200"); time.sleep(0.4)
    time.sleep(1); shot("prot-no-answer")
    if not find("Liaison absente"): problems.append("Protector does not say that its link is missing")
    sh(f"kill -CONT {who}"); time.sleep(2); t = time.time()
    if find("Liaison absente") and not tap("Réessayer", exact=True, must=False): problems.append("no way to try again")
    ok = back_again(was, t, 40); print(f"  asked again once the phone app answers: back after {time.time() - t:.1f} s"); time.sleep(4); shot("prot-back"); print(journal()[-1500:])
    if not ok: problems.append("the link of Protector did not come back after the phone app answered again")


def outside():
    """Recordings and settings copied to a folder chosen with Android's own window: Drive shows itself in the same one."""
    sh("mkdir -p /sdcard/Copies"); settings("Enregistrement automatique", wait=2); reach("Copies ailleurs", wait=2); shot("copies-off")
    tap("Choisir le dossier", exact=True, wait=3); shot("copies-window")
    if not find("Copies", exact=True):
        tap("Show roots", must=False, wait=1.5); shot("copies-roots"); tap("sdk_gphone", must=False, wait=2)
    reach("Copies", exact=True, wait=2, must=False); shot("copies-folder"); tap("Use this folder", must=False, wait=2) or tap("USE THIS FOLDER", must=False, wait=2); tap("ALLOW", exact=True, must=False, wait=2) or tap("Allow", exact=True, must=False, wait=2)
    time.sleep(12); shot("copies-on"); there = sh("ls -l /sdcard/Copies"); print(there)
    if "telephone-settings.json" not in there: problems.append("the settings were not copied"); print(logs("copies"))
    have = sh(f"ls /sdcard/Android/data/{PKG}/files/recordings").split()
    if have and "m4a" not in there: problems.append("the recordings were not copied"); print(logs("copies"))
    # The next one goes there by itself.
    n = there.count("m4a"); record_one("0639981249", "copies-recording"); time.sleep(35); now = sh("ls -l /sdcard/Copies").count("m4a"); print("  after a call:", n, ">", now)
    if now <= n: problems.append("a new recording was not copied"); print(logs("copies"), sh(f"dumpsys jobscheduler | grep -A12 '{PKG}/.*CopyJob' | head -40"))
    settings("Enregistrement automatique", wait=2); reach("Copies ailleurs", wait=2); reach("Reprendre les réglages de ce dossier", wait=2); tap("Restaurer", exact=True, must=False, wait=3); shot("copies-restored")


def ear():
    """A real sentence written down by the phone itself. The model really comes from the internet, once."""
    where = f"/sdcard/Android/data/{PKG}/files/recordings"; files = sh(f"ls -t {where}").split()
    if not files: record_one("0639981250", "ear-recording"); files = sh(f"ls -t {where}").split()
    subprocess.run(["curl", "-sSfL", "-o", "speech.mp3", "https://raw.githubusercontent.com/ggml-org/whisper.cpp/master/samples/jfk.mp3"], check=True)
    # The words of a president in place of the silence of the emulator.
    adb("push", "speech.mp3", "/data/local/tmp/speech.mp3"); owner = sh(f"stat -c %u:%g {where}/{files[0]}").strip(); sh(f"cat /data/local/tmp/speech.mp3 > {where}/{files[0]}; chown {owner} {where}/{files[0]}")
    settings("Résumé par IA"); time.sleep(1); reach("Transcription sur le téléphone", wait=2); shot("ear-page"); tap("Télécharger", exact=True, wait=6); shot("ear-fetching")
    for _ in range(60):
        if any("ggml-base-q5_1.bin is" in l for l in logs(" ear").splitlines()): break
        time.sleep(4)
    print("  model:", logs(" ear").splitlines()[-2:]); shot("ear-here")
    if "is there" not in logs(" ear"): problems.append("the model did not arrive: " + logs(" ear")[-300:]); return
    settings("Enregistrements", must=False); time.sleep(2); w, h = (int(x) for x in re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])
    # The newest one is on top: opened, then written down.
    row = sorted((n for n in tree() if re.search(r"\d:\d\d", n.get("text", "")) and "," in n.get("text", "")), key=lambda n: box_top(n))[:1]
    if row: x, y = middle(row[0]); sh(f"input tap {x} {y}"); time.sleep(1.5)
    shot("ear-row"); tap("Résumé par IA", exact=True, wait=6); shot("ear-working")
    for _ in range(60):
        if "s of work" in logs(" ear"): break
        time.sleep(4)
    print("  work:", logs(" ear").splitlines()[-1:]); time.sleep(3); shot("ear-written"); tap("Voir le résumé", exact=True, must=False, wait=3); shot("ear-text")
    said = " ".join(n.get("text", "") for n in tree()).lower(); print("  words:", said[:400])
    if "country" not in said: problems.append("the phone did not write the sentence: " + said[:300])


def middle(n):
    a, b, c, d = (int(x) for x in re.findall(r"\d+", n.get("bounds"))); return (a + c) // 2, (b + d) // 2


def box_top(n): return middle(n)[1]


def bench():
    """How fast it starts and how much it takes. On this slow machine: only good to compare one version with the next."""
    sh("settings put global animator_duration_scale 1")
    for how in ("cold", "warm"):
        t = []
        for _ in range(6):
            sh("input keyevent 3"); time.sleep(1.5)
            if how == "cold":
                sh(f"am force-stop {run.PKG}"); time.sleep(1.5)
            t += [int(x) for x in re.findall(r"TotalTime: (\d+)", sh(f"am start -W -n {run.MAIN}"))]; time.sleep(2)
        print(f"  start, {how}: median {sorted(t)[len(t) // 2] if t else '?'} ms, {t}")
    run.tab("Contacts", must=False); sh(f"dumpsys gfxinfo {run.PKG} reset > /dev/null")
    for _ in range(6):
        sh("input swipe 540 1700 540 500 250"); time.sleep(0.6); sh("input swipe 540 500 540 1700 250"); time.sleep(0.6)
    g = sh(f"dumpsys gfxinfo {run.PKG}")
    print("  scrolling:", " | ".join(l.strip() for l in g.splitlines() if re.match(r"\s*(Total frames|Janky frames:|50th|90th|99th)", l))[:300])
    m = sh(f"dumpsys meminfo {run.PKG}")
    print("  memory:", " ".join((re.findall(r"TOTAL PSS:.*", m) or ["?"])[0].split())[:120])
    sh("input keyevent 3"); time.sleep(20)
    print("  processor, left alone in the background:", sh(f"top -b -n 1 -d 5 | grep {run.PKG[:20]} | head -3").strip()[:300] or "none")


def main():
    root()
    adb("push", APK, "/data/local/tmp/app.apk")
    world()
    # As if downloaded with a browser: Android then holds the restricted settings back.
    print(sh("pm install -r -g --package-source 4 /data/local/tmp/app.apk", timeout=240).strip())
    for k in ("window_animation_scale", "transition_animation_scale"):
        sh(f"settings put global {k} 0")
    run.animations(True)
    sh(f"cmd locale set-app-locales {PKG} --user 0 --locales fr-FR; cmd role add-role-holder --user 0 android.app.role.DIALER {PKG}")
    run.france(); run.vcard(); adb("logcat", "-c")
    launch()
    for _ in range(8):
        if not (tap("Suivant", must=False, tries=1) or tap("Plus tard", must=False, tries=1) or tap("Continuer sans Shizuku", must=False, tries=1)):
            break
    tap("Démarrer", must=False)
    # Named one by one at the end of the line: those, and nothing else.
    named = [globals()[a] for a in sys.argv[4:]]
    parts = (shizuku, slip, voice, bench, ai, summary, assistant, conversation, typed, standard, contacts, copies, relay, report, keyboard, far_ring, wishes)
    # "[bêta]" in the message of a commit: only that part, to know sooner.
    for part in named or tuple(dict.fromkeys(f for w, f in (("[standard]", shizuku), ("[standard]", standard), ("[appels]", shizuku), ("[appels]", desk_calls), ("[clavier]", shizuku), ("[clavier]", keyboard), ("[secours]", shizuku), ("[secours]", far_ring), ("[attente]", shizuku), ("[attente]", wishes), ("[son]", shizuku), ("[son]", ai), ("[son]", typed), ("[son]", link), ("[son]", conversation), ("[assistant]", shizuku), ("[assistant]", ai), ("[assistant]", conversation), ("[lien]", shizuku), ("[lien]", link), ("[lien]", ai), ("[lien]", typed), ("[texte]", shizuku), ("[texte]", ai), ("[texte]", typed), ("[texte]", relay), ("[icons]", run.icons), ("[maj]", run.update), ("[net]", run.offline)) if w in os.environ.get("MESSAGE", ""))) or ( (shizuku, slip) if "[slip]" in os.environ.get("MESSAGE", "") else (shizuku, root_link) if "[root]" in os.environ.get("MESSAGE", "") else (shizuku, slip, voice, bench) if "[bêta]" in os.environ.get("MESSAGE", "") else parts):
        print("==", part.__name__, flush=True)
        try:
            part()
        except Exception as e:
            problems.append(f"{part.__name__}: {e!r}")
            shot("error-" + part.__name__)
    log = adb("logcat", "-d", "-v", "time", timeout=120)
    open(f"{OUT}/logcat.txt", "w").write(log)
    # What the app itself wrote down, to read next to the pictures.
    for name, f in (("logbook", "log/now.txt"), ("logbook-before", "log/before.txt"), ("journal", "journal.txt")): open(f"{OUT}/{name}.txt", "w").write(sh(f"cat /data/data/{PKG}/files/{f} 2>/dev/null"))
    if os.path.exists(LOG):
        open(f"{OUT}/google.log", "w").write(open(LOG).read())
    for b in [b for b in log.split("FATAL EXCEPTION")[1:] if PKG in b[:600]][:5]:
        problems.append("crash" + b[:1800])
    text = "\n\n".join(problems) or "No problem found."
    open(f"{OUT}/report.txt", "w").write(text)
    print("\n==== report ====\n" + text)
    # The runner waits for every program this one started.
    subprocess.run(["sudo", "pkill", "-f", "fake_google.py"])
    sys.exit(1 if problems else 0)


main()
