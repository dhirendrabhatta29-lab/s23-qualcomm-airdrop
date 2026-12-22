# s23-qualcomm-airdrop

Native Apple AirDrop (AWDL) ported to a rooted Samsung Galaxy S23 (`SM-S911B` / `dm1q`). It runs on stock Qualcomm Wi-Fi firmware with SELinux Enforcing and loads the patched `qca_cld3_qca6490-awdl.ko` driver strictly in RAM from `/data`. A reboot without the module restores stock Wi-Fi because nothing in `/boot`, `/vendor`, or `/vendor_dlkm` gets modified.

This is a device-specific port of [Th0rgal/qualcomm-airdrop](https://github.com/Th0rgal/qualcomm-airdrop) (originally built for the Motorola Razr 60 Ultra on `WCN7851` / Linux `6.6.46`) adapted for the Galaxy S23's `SM8550` / `qca6490` (`WCN6855` / FastConnect 6900) driver on Linux `5.15.197`.

## Screenshots

| Home / Radar | Settings (`AirDrop ▾`) | Share Sheet |
| :---: | :---: | :---: |
| <img src="docs/assets/home-radar.png" width="240" alt="AirDrop radar home screen on Galaxy S23" /> | <img src="docs/assets/settings-sheet.png" width="240" alt="AirDrop settings bottom sheet opened from top-left title" /> | <img src="docs/assets/share-sheet.png" width="240" alt="AirDrop share sheet with Samsung Quick Share handoff" /> |

## Tested hardware and build

| Field | Value |
| --- | --- |
| Device | Samsung Galaxy S23 (`SM-S911B` / `dm1q`) |
| SoC / Platform | Qualcomm Snapdragon 8 Gen 2 (`SM8550` / `kalama`) |
| Wi-Fi Chip / Driver | FastConnect 6900 (`qca6490`), stock `5.2.1.55D-260827A` |
| Kernel | `5.15.197-android13-8-34343818-abS911BXXSAGZK4` |
| Compiler / ABI | `Android clang 14.0.7 (r450784e)`, `CONFIG_LTO_CLANG_FULL=y`, `CONFIG_CFI_CLANG=y`, `CONFIG_MODVERSIONS=y` |
| Root / SELinux | KernelSU (`uid=0`, `u:r:ksu:s0`), SELinux `Enforcing` |
| Verified peer | iPhone (AirDrop set to Everyone) on Channel 149 (`5745 MHz`) |

Verified live on the S23:

- **Receive:** `IMG_6091.MOV` (15,134,528 bytes) received from an iPhone into `/sdcard/Download/AirDrop/IMG_6091.MOV`.
- **Send discovery:** `airdropctl browse 5` discovered the nearby iPhone (`76:76:b4:5e:56:e1`, port `8770`).
- **TX bridge health:** `tx_acc=15759 tx_sub=15742 tx_cmp=15742 tx_drop=17 tx_st=0 rx_flt=1/1(1)`.
- **Wi-Fi coexistence:** `wlan0` stays up with an IP address (`192.168.1.84/24`) while `awdlmon0` runs on Ch 149.

## How it works

```text
+----------------------------------------------------------------------+
|  Android App (s23-airdrop-release.apk)                               |
|  - AirDrop radar home + incoming Accept/Decline card                 |
|  - Settings sheet behind top-left "AirDrop v"                        |
|  - BLE Continuity 0x004C (type 0x05) wake advertising                |
|  - Share sheet with Samsung Quick Share fallback handoff             |
+----------------------------------------------------------------------+
|  owly-aarch64-musl + airdropd / airdropctl                           |
|  - AWDL TAP interface (awdl0) + mDNS (_airdrop._tcp.local)           |
|  - HTTPS/TLS AirDrop server on :8771                                 |
+----------------------------------------------------------------------+
|  RAM-only kernel driver (qca_cld3_qca6490-awdl.ko)                   |
|  - Concurrent awdlndi0 (WMI_VDEV_TYPE_NDI + self-peer) + awdlmon0    |
|  - Raw 00:17:f2 Action & 0x0088 QoS Data TX bridge                   |
|  - WMI_VDEV_ADD_MAC_ADDR_TO_RX_FILTER_CMDID hardware 802.11 ACKs     |
+----------------------------------------------------------------------+
|  Stock Samsung qca6490 Wi-Fi firmware (unmodified)                   |
+----------------------------------------------------------------------+
```

### What changed for the S23 port

The upstream Razr patches target `qcacld-3.0` `5.2.1.114E` on Linux `6.6` (`peach_v2`). Getting them running on `qca6490` (`5.2.1.66J` source base matching the S23's `5.2.1.55D` ABI) required a few specific fixes:

1. **Exact kernel ABI match (`s23-port/scripts/build_s23_baseline.sh`):** Built with `clang-r450784e`, Full LTO, CFI, and the stock symbol CRCs pulled from the running phone (`517` base symbols plus `strscpy=0xdd64e639` and `kstrtobool=0x124bad4d`). A trailing 8-byte pad on `struct cfg80211_ops` aligns it to the stock `1096` bytes.
2. **NDI self-peer creation (`s23-port/patches/s23-ndi-self-peer.patch`):** In `5.2.1.66J`, `mlme_vdev_uses_self_peer()` omitted `WMI_VDEV_TYPE_NDI`. Without it, `awdlndi0` had no self-peer and the TX bridge dropped every outbound frame (`AWDLTX: no self-peer for NDI vdev=1`). Adding `WMI_VDEV_TYPE_NDI` fixed both create and delete paths symmetrically.
3. **Keeping `wlan0` connected (`s23-port/patches/s23-wlan-hdd-main-coexist.patch`):** Samsung's 5-argument `wlan_hdd_add_monitor_check()` forcibly disconnected `wlan0` whenever a monitor vdev was added. Guarding that disconnect with `!hdd_awdl_mon_coexist_owned()` lets `wlan0` stay associated alongside `awdlmon0`.
4. **Pre-MLO / Lithium monitor filter port (`s23-port/patches/s23-dp-mon-filter-qca6490.patch`):** Adapted `dp_mon_filter.c` and `wlan_hdd_awdl.h` from `peach_v2` / `deflink` APIs to `TARGET_TYPE_QCA6490` and Linux `5.15`.
5. **Companion Android app changes:**
   - Moved all settings (device name, download directory, AWDL channel, reload driver, logs) behind the clickable top-left `AirDrop ▾` header.
   - Replaced the home and receiving UI with a pulsing concentric AirDrop radar, segmented bottom mode selector (`Off` / `Ask First` / `Auto-Accept`), and an incoming transfer card.
   - Removed the Dynamic Island overlay (`AirDropIslandOverlay.kt`, `SYSTEM_ALERT_WINDOW`, and overlay prompts) in favor of standard high-priority notifications and the in-app card.
   - Changed the launcher icon (light, dark, and monochrome) to the concentric AirDrop wave mark.
   - Updated the Share Sheet's fallback button to launch Samsung Quick Share (`com.samsung.android.app.sharelive/.presentation.main.MainActivity`) first, falling back to Google Play services Nearby Share if Samsung Quick Share isn't present.

## Installation

The KernelSU/Magisk zip does **not** install the Android app automatically, so install both the module zip and the APK from the [v1.0.0 release](https://github.com/dhirendrabhatta29-lab/s23-qualcomm-airdrop/releases/tag/v1.0.0).

1. Verify checksums with `SHA256SUMS` if you want:
   ```sh
   sha256sum -c SHA256SUMS
   ```
2. Flash `s23-airdrop-ksu-v1.0.0.zip` in **KernelSU Manager** (or Magisk Manager).
3. Reboot the phone. `service.sh` loads `qca_cld3_qca6490-awdl.ko` in RAM and starts `airdropd`.
4. Install `s23-airdrop-release.apk` separately.
5. Grant **Superuser** to AirDrop in KernelSU Manager, open the app, and allow **Nearby devices / Bluetooth** and **Notifications**.
6. Tap **AirDrop ▾** in the top left if you need to change your device name, download folder, or social channel (`Ch 149` is the default recommendation for 5 GHz discovery; try `Ch 44` if your region's iPhones listen there).

### CLI commands (root)

```sh
/data/adb/modules/razr-airdrop/bin/airdropctl status
/data/adb/modules/razr-airdrop/bin/airdropctl set-mode ask|auto|off
/data/adb/modules/razr-airdrop/bin/airdropctl set-config --channel 149
/data/adb/modules/razr-airdrop/bin/airdropctl browse 5
```

### Uninstall / recovery

Disable or remove the module in KernelSU Manager and reboot. Since the kernel module is only loaded in RAM, removing it leaves your stock Wi-Fi driver and partitions unchanged.

## Important notes and limitations

- **Exact kernel match required:** `qca_cld3_qca6490-awdl.ko` is built specifically for `5.15.197-android13-8-34343818-abS911BXXSAGZK4`. After a Samsung OTA kernel update, the module will refuse to load and needs to be rebuilt against the new kernel ABI.
- **No direct injection inside Samsung Quick Share's UI:** Samsung's Quick Share app (`com.samsung.android.app.sharelive`) is closed-source with no third-party plugin API. Use the AirDrop target in One UI's share sheet; from there, you can tap the Quick Share button to hand off files to Samsung Quick Share.
- **Single social channel at a time:** The radio announces on one configured channel (149, 44, or 6) rather than following every peer's channel sequence, so discovery can take a few seconds.
- **Transfer speed:** Data moves over a monitor vdev and userspace TAP without hardware Block-Ack aggregation, so transfers are slower than iPhone-to-iPhone.

## Building from source

The S23-specific build scripts live in `s23-port/scripts/` (built under WSL2 Ubuntu with AOSP `clang-r450784e`):

```bash
bash s23-port/scripts/build_s23_baseline.sh   # Gate 1 baseline .ko matching stock ABI
bash s23-port/scripts/build_s23_awdl.sh       # Patched qca_cld3_qca6490-awdl.ko
bash s23-port/scripts/build_s23_apk.sh        # Release Android APK
bash s23-port/scripts/package_s23_ksu.sh      # Flashable KernelSU/Magisk zip
```

## Credits

- **[Th0rgal/qualcomm-airdrop](https://github.com/Th0rgal/qualcomm-airdrop)** — original RAM-only Qualcomm `qcacld-3.0` AWDL architecture, kernel bridge, Magisk/KernelSU module, and Android companion app (MIT for scripts/app/module, GPL-2.0 for kernel patches).
- **[t4t5/omdrop-owl](https://github.com/t4t5/omdrop-owl)** — Rust AWDL and AirDrop userspace implementation (MIT).
- **[seemoo-lab/owl](https://github.com/seemoo-lab/owl)** and [Open Wireless Link](https://owlink.org/) — SEEMOO, TU Darmstadt AWDL protocol research.
- **LineageOS** (`android_kernel_samsung_sm8550` / `android_kernel_samsung_sm8550-modules`) — SM8550 kernel and `qca6490` WLAN source base used for compilation.

## License

Scripts, KernelSU/Magisk module files, and the Android app are MIT-licensed. Kernel patches are GPL-2.0 to match the Qualcomm `qcacld-3.0` / `qca-wifi-host-cmn` files they modify. Apple, AirDrop, and AWDL are trademarks of Apple Inc. This is an independent interoperability project with no affiliation with Apple, Samsung, Qualcomm, or Motorola.
