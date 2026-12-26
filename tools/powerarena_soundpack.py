"""PowerArena Windows companion: local audio conversion, packing and LAN upload."""
import http.client
import ipaddress
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
from urllib.parse import urlsplit
import zipfile
import io

EVENTS = {
    "round_start": "Round start", "ct_win": "CT round win", "t_win": "T round win",
    "bomb_planted": "Bomb planted", "bomb_defused": "Bomb defused",
    "bomb_exploded": "Bomb exploded", "match_win": "Match victory",
    "match_loss": "Match defeat", "match_draw": "Match draw",
    "mvp_primary": "Primary player MVP", "mvp_secondary": "Secondary player MVP",
}
AUDIO = {".wav", ".mp3", ".ogg", ".flac", ".m4a"}
SOURCE = AUDIO | {".vsnd_c"}
FILE_LIMIT = 8 * 1024 * 1024
PACK_LIMIT = 32 * 1024 * 1024
FORMAT = "PowerArena SoundPack v1"
CLI_NAME = "Source2Viewer-CLI.exe" if os.name == "nt" else "Source2Viewer-CLI"


def find_cli():
    for path in (Path.cwd() / CLI_NAME, Path(__import__("sys").executable).parent / CLI_NAME):
        if path.is_file():
            return str(path)
    return shutil.which(CLI_NAME) or ""


def match_folder(folder):
    """Find exact event-named loose files, never crawl game archives."""
    folder = Path(folder)
    result = {}
    for slot in EVENTS:
        matches = sorted(p for p in folder.iterdir()
                         if p.is_file() and p.stem.lower() == slot
                         and p.suffix.lower() in SOURCE)
        if len(matches) > 1:
            raise ValueError(f"Multiple files for {slot}; choose one manually.")
        if matches:
            result[slot] = matches[0]
    return result


def convert_resource(source, cli, temp):
    source = Path(source).resolve(strict=True)
    if source.suffix.lower() in AUDIO:
        return source
    if source.suffix.lower() != ".vsnd_c":
        raise ValueError("Choose a loose audio resource or standard audio file.")
    executable = Path(cli).resolve(strict=True) if cli else None
    if executable is None or not executable.is_file():
        raise ValueError("Select your installed Source2Viewer-CLI executable.")
    # Stage one explicitly supplied resource in an isolated directory; no VPK or Steam input.
    with tempfile.TemporaryDirectory(dir=temp) as work:
        work = Path(work)
        staged = work / "source.vsnd_c"
        shutil.copyfile(source, staged)
        output = work / "output"
        output.mkdir()
        proc = subprocess.run(
            [str(executable), "--input", str(staged), "--output", str(output)],
            cwd=work, capture_output=True, timeout=90,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
        if proc.returncode:
            raise ValueError(f"S2V conversion failed (exit {proc.returncode}) for {source.name}.")
        files = [p for p in output.rglob("*") if p.is_file() and p.suffix.lower() in AUDIO]
        if len(files) != 1:
            raise ValueError(f"Expected one supported audio file from {source.name}.")
        dest = Path(temp) / (work.name + files[0].suffix.lower())
        shutil.copyfile(files[0], dest)
        return dest


def audio_valid(data, ext):
    if len(data) < 12:
        return False
    return {
        ".wav": data[:4] == b"RIFF" and data[8:12] == b"WAVE",
        ".ogg": data[:4] == b"OggS", ".flac": data[:4] == b"fLaC",
        ".m4a": data[4:8] == b"ftyp",
        ".mp3": data[:3] == b"ID3" or (data[0] == 255 and data[1] & 224 == 224),
    }.get(ext, False)


def build_pack(mapping, cli="", progress=lambda _: None):
    if not mapping or set(mapping) - EVENTS.keys():
        raise ValueError("Select at least one valid event.")
    total = 0
    stream = io.BytesIO()
    with tempfile.TemporaryDirectory(prefix="PowerArena-") as temp:
        with zipfile.ZipFile(stream, "w", compression=zipfile.ZIP_STORED) as archive:
            archive.writestr("format.txt", FORMAT)
            for slot in EVENTS:
                if slot not in mapping:
                    continue
                progress(f"Preparing {EVENTS[slot]}…")
                path = convert_resource(mapping[slot], cli, temp)
                ext = path.suffix.lower()
                with path.open("rb") as f:
                    data = f.read(FILE_LIMIT + 1)
                if len(data) > FILE_LIMIT or not audio_valid(data, ext):
                    raise ValueError(f"{EVENTS[slot]}: invalid audio or exceeds 8 MiB.")
                total += len(data)
                if total > PACK_LIMIT:
                    raise ValueError("SoundPack exceeds 32 MiB.")
                archive.writestr(slot + ext, data)
    result = stream.getvalue()
    if len(result) > PACK_LIMIT:
        raise ValueError("SoundPack exceeds the 32 MiB upload limit.")
    return result


def destination(url):
    try:
        parsed = urlsplit(url.strip())
        host = ipaddress.IPv4Address(parsed.hostname or "")
        local = any(host in ipaddress.IPv4Network(net)
                    for net in ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16"))
        match = re.fullmatch(r"/setup/([A-Za-z0-9_-]{16,128})(?:/sound)?/?", parsed.path)
        if (not local or parsed.scheme != "http" or parsed.port != 8787 or
                parsed.username or parsed.password or parsed.query or parsed.fragment or not match):
            raise ValueError()
        return str(host), "/setup/" + match.group(1) + "/sound"
    except ValueError:
        raise ValueError("Paste the private IPv4 setup URL shown on your Fire TV (port 8787).") from None


def request(url, action, data=None):
    host, path = destination(url)
    conn = http.client.HTTPConnection(host, 8787, timeout=35)
    try:
        headers = {"X-PowerArena-Local": "1", "Content-Type": "application/octet-stream"} if data is not None else {}
        conn.request("POST" if data is not None else "GET", path + "/" + action, data, headers)
        res = conn.getresponse()
        body = res.read(4096)
        if res.status != 200:
            raise ValueError(f"Fire TV returned HTTP {res.status}. Check Settings mode and setup URL.")
        return body
    finally:
        conn.close()


def upload(url, pack, slots):
    # Verify existing API, then send and check inventory; redirects/proxies are never used.
    inventory = json.loads(request(url, "inventory"))
    if not isinstance(inventory, dict) or not set(EVENTS).issubset(inventory):
        raise ValueError("The destination did not return a PowerArena Sound Studio inventory.")
    if request(url, "pack", pack).strip() != b"OK":
        raise ValueError("Unexpected upload response.")
    state = json.loads(request(url, "inventory"))
    if not all(state.get(slot) is True for slot in slots):
        raise ValueError("Upload acknowledged, but inventory verification failed.")


def main():
    import sys
    if "--self-test" in sys.argv:
        assert destination("http://10.0.0.2:8787/setup/abcdefghijklmnop")[0] == "10.0.0.2"
        return
    import tkinter as tk
    from tkinter import ttk, filedialog, messagebox
    import queue
    import threading

    root = tk.Tk()
    root.title("PowerArena | SoundPack Studio")
    root.geometry("880x710")
    root.minsize(740, 640)
    style = ttk.Style(root)
    style.theme_use("clam")
    style.configure("TFrame", background="#151b25")
    style.configure("TLabel", background="#151b25", foreground="#e8edf6", font=("Segoe UI", 10))
    style.configure("Title.TLabel", font=("Segoe UI", 24, "bold"))
    style.configure("TCheckbutton", background="#151b25", foreground="#e8edf6")
    style.configure("TButton", padding=6)
    container = ttk.Frame(root, padding=20)
    container.pack(fill="both", expand=True)
    container.columnconfigure(1, weight=1)
    ttk.Label(container, text="PowerArena SoundPack Studio", style="Title.TLabel").grid(row=0, column=0, columnspan=3, sticky="w")
    ttk.Label(container, text="Local resource conversion · Event audio · Fire TV upload").grid(row=1, column=0, columnspan=3, sticky="w", pady=(0, 12))
    cli = tk.StringVar(value=find_cli())
    url = tk.StringVar()
    rights = tk.BooleanVar()
    status = tk.StringVar(value="Choose authorized audio files or an event-named folder.")
    vars_ = {slot: tk.StringVar() for slot in EVENTS}
    buttons = []

    def browse(var, types):
        p = filedialog.askopenfilename(filetypes=types)
        if p:
            var.set(p)

    def btn(label, command, row, col):
        b = ttk.Button(container, text=label, command=command)
        b.grid(row=row, column=col, sticky="ew", padx=(5, 0), pady=2)
        buttons.append(b)
        return b

    ttk.Label(container, text="S2V CLI (optional)").grid(row=2, column=0, sticky="w")
    ttk.Entry(container, textvariable=cli).grid(row=2, column=1, sticky="ew")
    btn("Browse…", lambda: browse(cli, [("S2V executable", "*.exe"), ("All files", "*")]), 2, 2)
    ttk.Label(container, text="Fire TV setup URL").grid(row=3, column=0, sticky="w")
    ttk.Entry(container, textvariable=url).grid(row=3, column=1, columnspan=2, sticky="ew", padx=(0, 2))

    def folder():
        p = filedialog.askdirectory()
        if not p:
            return
        try:
            matches = match_folder(p)
            for k, v in matches.items():
                vars_[k].set(str(v))
            status.set(f"Mapped {len(matches)} event files. Existing unmatched selections retained.")
        except (OSError, ValueError) as e:
            messagebox.showerror("Folder import", str(e))

    btn("Auto-map folder…", folder, 4, 2)
    ttk.Label(container, text="Event slots", font=("Segoe UI", 12, "bold")).grid(row=4, column=0, sticky="w")
    for row, (slot, label) in enumerate(EVENTS.items(), 5):
        ttk.Label(container, text=label).grid(row=row, column=0, sticky="w")
        ttk.Entry(container, textvariable=vars_[slot]).grid(row=row, column=1, sticky="ew")
        btn("Choose…", lambda v=vars_[slot]: browse(v, [("Audio", "*.wav *.mp3 *.ogg *.flac *.m4a *.vsnd_c"), ("All files", "*")]), row, 2)
    ttk.Checkbutton(container, text="I have permission to copy and use these audio resources.", variable=rights).grid(row=16, column=0, columnspan=3, sticky="w", pady=8)
    messages = queue.Queue()
    busy = False

    def start(send):
        nonlocal busy
        if busy:
            return
        if not rights.get():
            messagebox.showerror("Permission required", "Confirm you have rights to the selected audio.")
            return
        mapping = {k: v.get().strip() for k, v in vars_.items() if v.get().strip()}
        target = url.get()
        tool = cli.get().strip()
        save = filedialog.asksaveasfilename(defaultextension=".powerpack", filetypes=[("PowerArena pack", "*.powerpack")]) if not send else ""
        if not send and not save:
            return
        busy = True
        for b in buttons:
            b.configure(state="disabled")
        status.set("Preparing soundpack…")

        def worker():
            try:
                if send:
                    destination(target)
                pack = build_pack(mapping, tool, lambda t: messages.put(("progress", t)))
                if send:
                    messages.put(("progress", "Uploading to Fire TV…"))
                    upload(target, pack, mapping)
                    messages.put(("done", f"Imported and verified {len(mapping)} event slots on Fire TV."))
                else:
                    Path(save).write_bytes(pack)
                    messages.put(("done", f"Saved {len(mapping)} event slots to {Path(save).name}."))
            except Exception as e:
                messages.put(("error", str(e)))

        threading.Thread(target=worker, daemon=True).start()

    def tick():
        nonlocal busy
        while not messages.empty():
            kind, msg = messages.get_nowait()
            status.set(msg)
            if kind != "progress":
                busy = False
                for b in buttons:
                    b.configure(state="normal")
                if kind == "error":
                    messagebox.showerror("SoundPack Studio", msg)
        root.after(100, tick)

    btn("Generate pack…", lambda: start(False), 17, 0)
    btn("Generate + upload", lambda: start(True), 17, 2)
    ttk.Label(container, textvariable=status, wraplength=780).grid(row=18, column=0, columnspan=3, sticky="w", pady=10)
    root.after(100, tick)
    root.mainloop()


if __name__ == "__main__":
    main()
