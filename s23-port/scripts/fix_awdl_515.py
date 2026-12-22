from pathlib import Path

BASE = Path('/home/dhire/s23-airdrop-build/src/wlan-awdl')
CLD = BASE / 'qcacld-3.0'
CMN = BASE / 'qca-wifi-host-cmn'

# 1. wlan_hdd_awdl.h
p = CLD / 'core/hdd/src/wlan_hdd_awdl.h'
t = p.read_text()

old_flags = '''static int hdd_awdl_set_other_bss_flags(struct hdd_context *hdd_ctx)
{
\tvoid *soc = cds_get_context(QDF_MODULE_ID_SOC);
\tcdp_config_param_type value = { 0 };
\tQDF_STATUS status;

\tif (!soc)
\t\treturn -ENODEV;
\tif (hdd_awdl_mon_flags_owned)
\t\treturn 0;
\tstatus = cdp_txrx_get_psoc_param(soc, CDP_MONITOR_FLAG, &value);
\tif (QDF_IS_STATUS_ERROR(status))
\t\treturn qdf_status_to_os_return(status);
\thdd_awdl_saved_mon_flags = value.cdp_monitor_flag;
\tWRITE_ONCE(hdd_awdl_mon_flags_owned, true);
\tucfg_dp_set_mon_conf_flags(hdd_ctx->psoc,
\t\t\t\t   hdd_awdl_saved_mon_flags |
\t\t\t\t   QDF_MONITOR_FLAG_OTHER_BSS);
\tpr_info("AWDLMON: enabled OTHER_BSS saved_flags=0x%x\\n",
\t\thdd_awdl_saved_mon_flags);
\treturn 0;
}

static void hdd_awdl_restore_other_bss_flags(struct hdd_context *hdd_ctx)
{
\tif (!hdd_awdl_mon_flags_owned)
\t\treturn;
\tif (hdd_ctx && hdd_ctx->psoc)
\t\tucfg_dp_set_mon_conf_flags(hdd_ctx->psoc,
\t\t\t\t\t   hdd_awdl_saved_mon_flags);
\tWRITE_ONCE(hdd_awdl_mon_flags_owned, false);
\tpr_info("AWDLMON: restored mon_flags=0x%x\\n",
\t\thdd_awdl_saved_mon_flags);
}'''

new_flags = '''static int hdd_awdl_set_other_bss_flags(struct hdd_context *hdd_ctx)
{
\t(void)hdd_ctx;
\tif (hdd_awdl_mon_flags_owned)
\t\treturn 0;
\tWRITE_ONCE(hdd_awdl_mon_flags_owned, true);
\tpr_info("AWDLMON: enabled coexist mode\\n");
\treturn 0;
}

static void hdd_awdl_restore_other_bss_flags(struct hdd_context *hdd_ctx)
{
\t(void)hdd_ctx;
\tif (!hdd_awdl_mon_flags_owned)
\t\treturn;
\tWRITE_ONCE(hdd_awdl_mon_flags_owned, false);
\tpr_info("AWDLMON: disabled coexist mode\\n");
}'''

assert old_flags in t, 'old_flags not found'
t = t.replace(old_flags, new_flags, 1)

# Remove ucfg_dp_update_intf_mac
t = t.replace(
    '\t\tucfg_dp_update_intf_mac(hdd_ctx->psoc, &mon->mac_addr,\n'
    '\t\t\t\t\t&mac_addr, mon->deflink->vdev);\n',
    ''
)

# hdd_awdl_on_mon_open: direct wlan_hdd_set_mon_chan(adapter, freq, CH_WIDTH_20MHZ)
old_open = '''\tstruct hdd_monitor_ctx *ctx;
\tuint32_t freq;
\tint ret;

\tif (!adapter || adapter != READ_ONCE(hdd_awdl_mon_adapter))
\t\treturn;

\t/* Restore 8192 MTU after hdd_mon_mode_ether_setup() resets it to 1500 */
\tif (adapter->dev)
\t\tadapter->dev->mtu = 8192;

\tfreq = READ_ONCE(hdd_awdl_freq_mhz);
\tctx = WLAN_HDD_GET_MONITOR_CTX_PTR(adapter->deflink);
\tif (ctx) {
\t\tctx->freq = freq;
\t\tctx->bandwidth = CH_WIDTH_20MHZ;
\t\tctx->phy_mode = hdd_cfg_xlate_to_csr_phy_mode(eHDD_DOT11_MODE_11n);
\t\tret = wlan_hdd_set_mon_chan(adapter);
\t\tif (ret)
\t\t\tpr_err("AWDL: initial set_mon_chan freq=%u failed (%d)\\n",
\t\t\t       freq, ret);
\t}'''

new_open = '''\tuint32_t freq;
\tint ret;

\tif (!adapter || adapter != READ_ONCE(hdd_awdl_mon_adapter))
\t\treturn;

\t/* Restore 8192 MTU after hdd_mon_mode_ether_setup() resets it to 1500 */
\tif (adapter->dev)
\t\tadapter->dev->mtu = 8192;

\tfreq = READ_ONCE(hdd_awdl_freq_mhz);
\tret = wlan_hdd_set_mon_chan(adapter, freq, CH_WIDTH_20MHZ);
\tif (ret)
\t\tpr_err("AWDL: initial set_mon_chan freq=%u failed (%d)\\n",
\t\t       freq, ret);'''

assert old_open in t, 'old_open not found'
t = t.replace(old_open, new_open, 1)

# hdd_awdl_freq_set: direct wlan_hdd_set_mon_chan(mon, freq, CH_WIDTH_20MHZ)
old_freq = '''\tstruct hdd_adapter *mon;
\tstruct hdd_monitor_ctx *ctx;
\tstruct osif_vdev_sync *sync;'''
new_freq = '''\tstruct hdd_adapter *mon;
\tstruct osif_vdev_sync *sync;'''
assert old_freq in t, 'old_freq not found'
t = t.replace(old_freq, new_freq, 1)

old_freq2 = '''\t\t\tctx = WLAN_HDD_GET_MONITOR_CTX_PTR(mon->deflink);
\t\t\tif (ctx) {
\t\t\t\tctx->freq = freq;
\t\t\t\tctx->bandwidth = CH_WIDTH_20MHZ;
\t\t\t\tret = wlan_hdd_set_mon_chan(mon);
\t\t\t}'''
new_freq2 = '''\t\t\tret = wlan_hdd_set_mon_chan(mon, freq, CH_WIDTH_20MHZ);'''
assert old_freq2 in t, 'old_freq2 not found'
t = t.replace(old_freq2, new_freq2, 1)

# wlan_hdd_add_monitor_check: 5 args
t = t.replace(
    'wlan_hdd_add_monitor_check(hdd_ctx, &mon, "awdlmon0", true,\n'
    '\t\t\t\t\t NET_NAME_UNKNOWN, false);',
    'wlan_hdd_add_monitor_check(hdd_ctx, &mon, "awdlmon0", true,\n'
    '\t\t\t\t\t NET_NAME_UNKNOWN);'
)

# Remove ->deflink everywhere in wlan_hdd_awdl.h
t = t.replace('->deflink', '')
# Also unused hdd_awdl_saved_mon_flags
t = t.replace('static uint32_t hdd_awdl_saved_mon_flags;\n', '')

p.write_text(t)

# 2. wlan_hdd_nan_datapath.c
p2 = CLD / 'core/hdd/src/wlan_hdd_nan_datapath.c'
t2 = p2.read_text()
t2 = t2.replace('hdd_vdev_destroy(adapter->deflink);', 'hdd_vdev_destroy(adapter);')
p2.write_text(t2)

# 3. dp_mon_filter.c
p3 = CMN / 'dp/wifi3.0/monitor/dp_mon_filter.c'
t3 = p3.read_text()
t3 = t3.replace('if ((soc->mon_flags & QDF_MONITOR_FLAG_OTHER_BSS) && mon)', 'if (mon)')
p3.write_text(t3)

print('FIX_AWDL_515_OK')
