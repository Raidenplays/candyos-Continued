// CandyOS web installer (candyos.net/install).
//
// Flashes CandyOS Recovery over fastboot (fastboot.js) and sideloads the CandyOS zip over
// ADB (WebADB), all from the browser with WebUSB. The person picks files they downloaded
// from the downloads page; nothing is fetched by the page itself.
//
// Each phone's steps come from the page (window.CANDYOS_DEVICES, filled in by the site from
// DEVICES in app.py), so adding a phone there adds it here.

import { FastbootDevice, setDebugLevel } from "android-fastboot/dist/fastboot.mjs";
import { Adb, AdbDaemonTransport } from "@yume-chan/adb";
import { AdbDaemonWebUsbDeviceManager } from "@yume-chan/adb-daemon-webusb";
import AdbWebCredentialStore from "@yume-chan/adb-credential-web";

setDebugLevel(0);

const $ = (sel) => document.querySelector(sel);
const DEVICES = window.CANDYOS_DEVICES || {};

const state = {
    code: null,       // phone codename, e.g. "FP4"
    files: {},        // role -> File (e.g. "recovery" -> recovery.img)
    fastboot: null,
    busy: false,
};

// --- log and progress -------------------------------------------------------------------

function log(text, kind = "") {
    const line = document.createElement("div");
    line.className = "logline " + kind;
    line.textContent = text;
    $("#log").appendChild(line);
    $("#log").scrollTop = $("#log").scrollHeight;
}

function progress(label, fraction) {
    $("#progress").hidden = fraction === null;
    if (fraction === null) return;
    $("#progress-label").textContent = label;
    $("#progress-bar").style.width = Math.round(fraction * 100) + "%";
    $("#progress-pct").textContent = Math.floor(fraction * 100) + "%";
}

function step(n) {
    document.querySelectorAll(".istep").forEach((el) => {
        const k = +el.dataset.step;
        el.classList.toggle("active", k === n);
        el.classList.toggle("done", k < n);
    });
    const el = document.querySelector(`.istep[data-step="${n}"]`);
    if (el) el.scrollIntoView({ behavior: "smooth", block: "start" });
}

async function guarded(fn) {
    if (state.busy) return;
    state.busy = true;
    document.body.classList.add("busy");
    try {
        await fn();
    } catch (e) {
        console.error(e);
        log("Stopped: " + (e && e.message ? e.message : e), "err");
        log("Nothing after this point was done. Check the cable, then try that step again.", "err");
        progress("", null);
    } finally {
        state.busy = false;
        document.body.classList.remove("busy");
    }
}

// --- step 1: phone and files -------------------------------------------------------------

function fileRoles(d) {
    // Every image the phone's flash steps use, then the CandyOS zip.
    const roles = [];
    for (const f of d.flash || []) {
        if (f.partition !== "reboot-bootloader" && !roles.includes(f.file)) roles.push(f.file);
    }
    if (d.preinstall) roles.push("preinstall");
    roles.push("zip");
    return roles;
}

function roleLabel(d, role) {
    if (role === "zip") return `candyos-<build>-<date>-${state.code}.zip`;
    if (role === "preinstall") return d.preinstall.file_label;
    return role;
}

function pickPhone(code) {
    state.code = code;
    state.files = {};
    const d = DEVICES[code];
    $("#files").innerHTML = "";
    for (const role of fileRoles(d)) {
        const row = document.createElement("label");
        row.className = "filerow";
        const optional = role === "preinstall";
        row.innerHTML = `<span class="fname"></span><input type="file">` +
            `<span class="fstate">${optional ? "only for a first install from stock" : "not chosen"}</span>`;
        row.querySelector(".fname").textContent = roleLabel(d, role);
        const input = row.querySelector("input");
        input.accept = role === "zip" || role === "preinstall" ? ".zip" : ".img";
        input.addEventListener("change", () => {
            const f = input.files[0];
            const st = row.querySelector(".fstate");
            const problem = f && checkFile(role, f);
            if (!f) {
                delete state.files[role];
                st.textContent = "not chosen";
            } else if (problem) {
                delete state.files[role];
                input.value = "";
                st.textContent = problem;
                st.className = "fstate bad";
                return;
            } else {
                state.files[role] = f;
                st.textContent = `${f.name} (${(f.size / 1e6).toFixed(1)} MB)`;
            }
            st.className = "fstate" + (f ? " ok" : "");
            updateFilesReady();
        });
        $("#files").appendChild(row);
    }
    $("#phone-notes").innerHTML = d.notes || "";
    $("#guide-link").href = `/guides/${code}`;
    $("#get-link").href = `/get/${code}`;
    $("#manual-flash").hidden = !!(d.flash && d.flash.length);
    updateFilesReady();
}

function checkFile(role, f) {
    const name = f.name.toLowerCase();
    if (role === "zip") {
        if (!name.endsWith(".zip")) return "That isn't a .zip file.";
        if (!name.includes("-" + state.code.toLowerCase())) {
            return `That zip isn't for the ${DEVICES[state.code].name}. Choose candyos-…-${state.code}.zip.`;
        }
        if (f.size < 300e6) return "That zip is too small to be a CandyOS build.";
        return null;
    }
    if (role === "preinstall") return name.endsWith(".zip") ? null : "That isn't a .zip file.";
    const base = role.replace(/\.img$/, "");
    if (!name.endsWith(".img") || !name.startsWith(base)) return `Choose ${role} from the downloads page.`;
    if (f.size > 256e6) return "That image is too big for this step.";
    return null;
}

function updateFilesReady() {
    const d = DEVICES[state.code];
    const needed = fileRoles(d).filter((r) => r !== "preinstall");
    const ready = needed.every((r) => state.files[r]);
    $("#files-next").disabled = !ready;
}

// --- step 2: connect in fastboot ------------------------------------------------------------

async function connectFastboot() {
    const d = DEVICES[state.code];
    const fb = new FastbootDevice();
    log("Asking the browser for the phone (fastboot mode)…");
    await fb.connect();
    state.fastboot = fb;

    const product = (await fb.getVariable("product")) || "";
    const unlocked = (await fb.getVariable("unlocked")) || "";
    const slot = await fb.getVariable("current-slot");
    log(`Connected: ${product || "unknown phone"}, bootloader ${unlocked === "yes" ? "unlocked" : "locked"}` +
        (slot ? `, slot ${slot}` : ""));

    const products = (d.products || [state.code]).map((p) => p.toLowerCase());
    if (!products.includes(product.toLowerCase())) {
        throw new Error(`This phone reports "${product}", not the ${d.name}. ` +
            "Pick the right phone at the top, or connect the right phone.");
    }
    if (unlocked !== "yes") {
        $("#unlock-help").hidden = false;
        throw new Error("The bootloader is locked. Unlock it first (see the install guide), then connect again.");
    }
    $("#unlock-help").hidden = true;
    step(3);
}

// --- step 3: flash CandyOS Recovery -------------------------------------------------------

async function partitionExists(fb, partition) {
    // Slot-less name (dtbo) or an explicit slot (recovery_a): ask for its size either way.
    for (const name of [partition, partition + "_a"]) {
        const size = await fb.getVariable("partition-size:" + name).catch(() => null);
        if (size && !/fail/i.test(size)) return true;
    }
    return false;
}

async function flashRecovery() {
    const d = DEVICES[state.code];
    const fb = state.fastboot;
    if (!fb) throw new Error("Connect the phone first.");
    const list = d.flash.map((f) => `${f.file} → ${f.partition}`).join("\n");
    if (!confirm(`Flash CandyOS Recovery to the ${d.name}?\n\n${list}\n\nKeep the cable plugged in.`)) return;

    // Check every partition exists before writing anything.
    for (const f of d.flash) {
        if (f.partition === "reboot-bootloader") continue;
        if (!(await partitionExists(fb, f.partition))) {
            throw new Error(`This phone has no "${f.partition}" partition, so nothing was flashed. ` +
                "Follow the install guide instead and let us know.");
        }
    }

    for (const f of d.flash) {
        if (f.partition === "reboot-bootloader") {
            log("Restarting the bootloader…");
            await fb.reboot("bootloader", true, () => {
                log("The phone restarted. Click Connect in the browser's prompt to continue.");
                return reconnectPrompt();
            });
            continue;
        }
        log(`Flashing ${f.file} to ${f.partition}…`);
        await fb.flashBlob(f.partition, state.files[f.file], (p) => progress(`${f.file} → ${f.partition}`, p));
        progress("", null);
        log(`Flashed ${f.partition}.`, "ok");
    }

    log("Restarting into CandyOS Recovery…");
    await fb.runCommand("reboot-recovery").catch(async () => {
        // Older bootloaders: fall back to the plain command name.
        await fb.runCommand("reboot:recovery");
    });
    state.fastboot = null;
    log("Done. The phone is starting CandyOS Recovery.", "ok");
    step(4);
}

function reconnectPrompt() {
    return new Promise((resolve) => {
        const b = $("#reconnect");
        b.hidden = false;
        b.onclick = async () => {
            b.hidden = true;
            await state.fastboot.connect();
            resolve();
        };
    });
}

// --- steps 4-5: ADB sideload ---------------------------------------------------------------

const SIDELOAD_BLOCK = 65536;

async function connectAdb() {
    const manager = AdbDaemonWebUsbDeviceManager.BROWSER;
    if (!manager) throw new Error("This browser can't use USB. Use Chrome or Edge.");
    log("Asking the browser for the phone (Apply from ADB)…");
    const device = await manager.requestDevice();
    if (!device) throw new Error("No phone was chosen.");
    const connection = await device.connect();
    const transport = await AdbDaemonTransport.authenticate({
        serial: device.serial,
        connection,
        credentialStore: new AdbWebCredentialStore("candyos.net installer"),
    });
    return new Adb(transport);
}

// adb's sideload protocol: the phone asks for blocks by number (8 ASCII digits), the
// computer sends each block, and the phone says DONEDONE (or FAILFAIL) at the end.
async function sideload(file, label) {
    const adb = await connectAdb();
    const blocks = Math.ceil(file.size / SIDELOAD_BLOCK);
    log(`Sending ${file.name} (${(file.size / 1e6).toFixed(0)} MB)…`);
    const socket = await adb.createSocket(`sideload-host:${file.size}:${SIDELOAD_BLOCK}`);
    const reader = socket.readable.getReader();
    const writer = socket.writable.getWriter();
    let pending = new Uint8Array(0);
    const sent = new Set();
    const decoder = new TextDecoder();
    let result = null;

    try {
        while (result === null) {
            const { value, done } = await reader.read();
            if (done) break;
            const merged = new Uint8Array(pending.length + value.length);
            merged.set(pending);
            merged.set(value, pending.length);
            pending = merged;
            while (pending.length >= 8) {
                const msg = decoder.decode(pending.subarray(0, 8));
                pending = pending.subarray(8);
                if (msg === "DONEDONE") { result = true; break; }
                if (msg === "FAILFAIL") { result = false; break; }
                const block = parseInt(msg, 10);
                if (!Number.isFinite(block) || block < 0 || block >= blocks) {
                    throw new Error(`The phone asked for something unexpected ("${msg}").`);
                }
                const start = block * SIDELOAD_BLOCK;
                const chunk = new Uint8Array(await file.slice(start, start + SIDELOAD_BLOCK).arrayBuffer());
                await writer.write(chunk);
                sent.add(block);
                progress(label, Math.min(sent.size / blocks, 1));
            }
        }
    } finally {
        progress("", null);
        reader.releaseLock();
        writer.releaseLock();
        await socket.close().catch(() => {});
        await adb.close().catch(() => {});
    }
    if (result !== true) {
        throw new Error("The phone reported the install failed. Look at the message on the phone's screen.");
    }
}

async function sideloadPreinstall() {
    const d = DEVICES[state.code];
    const f = state.files.preinstall;
    if (!f) throw new Error(`Choose ${d.preinstall.file_label} in step 1 first.`);
    await sideload(f, d.preinstall.file_label);
    log(`${d.preinstall.file_label} installed. ${d.preinstall.after}`, "ok");
}

async function sideloadCandy() {
    await sideload(state.files.zip, "Installing CandyOS");
    log("CandyOS is installed. On the phone, go back, then tap Reboot > System.", "ok");
    step(6);
}

// --- wiring ------------------------------------------------------------------------------

function init() {
    if (!navigator.usb) {
        $("#no-webusb").hidden = false;
        document.querySelectorAll(".istep button").forEach((b) => (b.disabled = true));
    }
    const sel = $("#phone");
    for (const [code, d] of Object.entries(DEVICES)) {
        const o = document.createElement("option");
        o.value = code;
        o.textContent = `${d.name} (${code})`;
        sel.appendChild(o);
    }
    const wanted = new URLSearchParams(location.search).get("phone");
    if (wanted && DEVICES[wanted]) sel.value = wanted;
    sel.addEventListener("change", () => pickPhone(sel.value));
    pickPhone(sel.value);

    $("#files-next").onclick = () => step(2);
    $("#fb-connect").onclick = () => guarded(connectFastboot);
    $("#flash").onclick = () => guarded(flashRecovery);
    $("#skip-flash").onclick = () => step(4);
    $("#pre-sideload").onclick = () => guarded(sideloadPreinstall);
    $("#wiped").onclick = () => step(5);
    $("#sideload").onclick = () => guarded(sideloadCandy);

    // Show the first-install-only step only for phones that have one.
    const showPre = () => ($("#preinstall").hidden = !DEVICES[state.code].preinstall);
    sel.addEventListener("change", showPre);
    showPre();
    step(1);

    window.addEventListener("beforeunload", (e) => {
        if (state.busy) { e.preventDefault(); e.returnValue = ""; }
    });
}

init();
