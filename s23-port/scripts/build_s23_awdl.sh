#!/usr/bin/env bash
set -euo pipefail

WORK="$HOME/s23-airdrop-build"
KSRC="$WORK/src/kernel"
KOUT="$WORK/kbuild-out"
OUT="$WORK/out"
WLAN_AWDL="$WORK/src/wlan-awdl"
CLANG_DIR="$WORK/toolchains/clang-r450784e"
BT_DIR="$WORK/toolchains/build-tools"
PBT_DIR="$WORK/toolchains/plat-build-tools"
JOBS="$(nproc)"

export PATH="$CLANG_DIR/bin:$PBT_DIR/bin:$BT_DIR/bin:$PATH"
export LD_LIBRARY_PATH="$BT_DIR/lib64:$PBT_DIR/lib64:${LD_LIBRARY_PATH:-}"
export CC="$CLANG_DIR/bin/clang"
export LD="$CLANG_DIR/bin/ld.lld"

ln -sfn ../qca-wifi-host-cmn "$WLAN_AWDL/qcacld-3.0/cmn"
ln -sfn ../fw-api "$WLAN_AWDL/qcacld-3.0/api"

make -C "$KSRC" O="$KOUT" \
  M="$WLAN_AWDL/qcacld-3.0" \
  ARCH=arm64 LLVM=1 LLVM_IAS=1 LOCALVERSION="" \
  KBUILD_MODPOST_WARN=0 \
  WLAN_ROOT="$WLAN_AWDL/qcacld-3.0" \
  WLAN_COMMON_ROOT="cmn" \
  WLAN_COMMON_INC="$WLAN_AWDL/qca-wifi-host-cmn" \
  WLAN_FW_API="$WLAN_AWDL/fw-api" \
  WLAN_PLATFORM_INC="$WLAN_AWDL/platform/inc" \
  CONFIG_QCA_CLD_WLAN=m \
  CONFIG_CNSS_OUT_OF_TREE=y \
  CONFIG_CNSS2=m \
  CONFIG_ICNSS2=m \
  CONFIG_CNSS2_QMI=y \
  CONFIG_ICNSS2_QMI=y \
  CONFIG_CNSS_QMI_SVC=m \
  CONFIG_CNSS_PLAT_IPC_QMI_SVC=m \
  CONFIG_CNSS_GENL=m \
  CONFIG_WCNSS_MEM_PRE_ALLOC=m \
  CONFIG_CNSS_UTILS=m \
  CONFIG_CNSS_HW_SECURE_DISABLE=y \
  CONFIG_BUS_AUTO_SUSPEND=y \
  BOARD_PLATFORM=kalama \
  WLAN_PROFILE=qca6490 \
  DYNAMIC_SINGLE_CHIP=qca6490 \
  MODNAME=qca6490 \
  DEVNAME=qca6490 \
  WLAN_CTRL_NAME=wlan \
  -j"$JOBS" modules

"$CLANG_DIR/bin/llvm-strip" --strip-debug \
  -o "$OUT/qca_cld3_qca6490-awdl.ko" \
  "$WLAN_AWDL/qcacld-3.0/qca6490.ko"

echo "=== AWDL BUILD COMPLETE ==="
ls -lh "$OUT/qca_cld3_qca6490-awdl.ko"
