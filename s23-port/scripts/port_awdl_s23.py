from pathlib import Path

BASE = Path('/home/dhire/s23-airdrop-build/src/wlan-awdl')
CLD = BASE / 'qcacld-3.0'
CMN = BASE / 'qca-wifi-host-cmn'

# Remove .rej / .orig files
for f in list(BASE.rglob('*.rej')) + list(BASE.rglob('*.orig')):
    f.unlink()

# 1. target_if_p2p.c: add #include "wlan_awdl_api.h"
p = CLD / 'components/target_if/p2p/src/target_if_p2p.c'
t = p.read_text()
if '"wlan_awdl_api.h"' not in t:
    t = t.replace('#include "init_deinit_lmac.h"\n', '#include "init_deinit_lmac.h"\n#include "wlan_awdl_api.h"\n', 1)
    p.write_text(t)

# 2. wlan_hdd_nan_datapath.c: add #include "wlan_awdl_api.h"
p = CLD / 'core/hdd/src/wlan_hdd_nan_datapath.c'
t = p.read_text()
if '"wlan_awdl_api.h"' not in t:
    t = t.replace('#include "wlan_dp_ucfg_api.h"\n', '#include "wlan_dp_ucfg_api.h"\n#include "wlan_awdl_api.h"\n', 1)
    p.write_text(t)

# 3. wlan_hdd_main.c: hook hdd_awdl_on_mon_chan + include wlan_hdd_awdl.h at end
p = CLD / 'core/hdd/src/wlan_hdd_main.c'
t = p.read_text()
old_mon = (
    '\t\t\thdd_err_rl("Failed monitor mode vdev up(status-%d)",\n'
    '\t\t\t\t  status);\n'
    '\n'
    '\t\tadapter->monitor_mode_vdev_up_in_progress = false;\n'
    '\t}\n'
)
new_mon = (
    '\t\t\thdd_err_rl("Failed monitor mode vdev up(status-%d)",\n'
    '\t\t\t\t  status);\n'
    '\n'
    '\t\tadapter->monitor_mode_vdev_up_in_progress = false;\n'
    '\t} else {\n'
    '\t\thdd_awdl_on_mon_chan(adapter, freq);\n'
    '\t}\n'
)
if 'hdd_awdl_on_mon_chan' not in t:
    assert old_mon in t, 'wlan_hdd_main.c set_mon_chan pattern not found'
    t = t.replace(old_mon, new_mon, 1)

if '"wlan_hdd_awdl.h"' not in t:
    t = t.rstrip() + '\n\n#ifdef FEATURE_MONITOR_MODE_SUPPORT\n#include "wlan_hdd_awdl.h"\n#endif\n'
p.write_text(t)

# 4. dp_mon_filter.c: port Peach monitor-coexist helpers to QCA6490 (Lithium 5.2.1.66J)
p = CMN / 'dp/wifi3.0/monitor/dp_mon_filter.c'
t = p.read_text()

# Replace Peach-specific / 6.6-specific block inserted by hunk #2 with Lithium/QCA6490 equivalent
helpers = '''extern bool hdd_awdl_mon_coexist_owned(void);
extern bool hdd_awdl_mon_regular_rx(void);
extern bool hdd_awdl_mon_mo_data_rx(void);

static QDF_STATUS
dp_mon_awdl_preserve_sta_offsets(struct dp_soc *soc,
\t\t\t\t struct htt_rx_ring_tlv_filter *filter)
{
\tif (!soc->rx_pkt_tlv_size ||
\t    soc->rx_pkt_tlv_size != soc->rx_mon_pkt_tlv_size)
\t\treturn QDF_STATUS_E_FAILURE;
\tfilter->offset_valid = true;
\tfilter->rx_packet_offset = soc->rx_pkt_tlv_size;
\tfilter->rx_header_offset = 0;
\tfilter->rx_mpdu_end_offset = 0;
\tfilter->rx_msdu_start_offset = 0;
\tfilter->rx_attn_offset = 0;
\tfilter->rx_mpdu_start_offset = hal_rx_mpdu_start_offset_get(soc->hal_soc);
\tfilter->rx_msdu_end_offset = hal_rx_msdu_end_offset_get(soc->hal_soc);
\tfilter->header_per_msdu = 0;
\treturn QDF_STATUS_SUCCESS;
}

static QDF_STATUS
dp_mon_awdl_native_sta_filter(struct dp_soc *soc,
\t\t\t      struct htt_rx_ring_tlv_filter *filter)
{
\tQDF_STATUS status;

\tqdf_mem_zero(filter, sizeof(*filter));
\tfilter->mpdu_start = 1;
\tfilter->msdu_end = 1;
\tfilter->packet = 1;
\tfilter->enable_fp = 1;
\tfilter->fp_mgmt_filter = FILTER_MGMT_ACTION | FILTER_MGMT_ACT_NO_ACK;
\tfilter->fp_ctrl_filter = FILTER_CTRL_BA_REQ;
\tfilter->fp_data_filter = FILTER_DATA_UCAST | FILTER_DATA_MCAST | FILTER_DATA_DATA;

\tfilter->enable_mo = 1;
\tfilter->mo_mgmt_filter = FILTER_MGMT_ACTION | FILTER_MGMT_ACT_NO_ACK;
\tif (hdd_awdl_mon_mo_data_rx())
\t\tfilter->mo_data_filter = FILTER_DATA_UCAST | FILTER_DATA_MCAST |
\t\t\t\t\t FILTER_DATA_DATA;

\tstatus = dp_mon_awdl_preserve_sta_offsets(soc, filter);
\tif (QDF_IS_STATUS_ERROR(status))
\t\treturn status;
#ifndef NO_RX_PKT_HDR_TLV
\tfilter->packet_header = 1;
\tfilter->rx_header_offset = hal_rx_pkt_tlv_offset_get(soc->hal_soc);
#endif
\treturn QDF_STATUS_SUCCESS;
}

'''

if 'dp_mon_awdl_preserve_sta_offsets' not in t:
    t = t.replace('QDF_STATUS\ndp_mon_ht2_rx_ring_cfg(', helpers + 'QDF_STATUS\ndp_mon_ht2_rx_ring_cfg(', 1)

t = t.replace(
    '\tint mac_id;\n'
    '\tint max_mac_rings = wlan_cfg_get_num_mac_rings(pdev->wlan_cfg_ctx);\n'
    '\tQDF_STATUS status = QDF_STATUS_SUCCESS;',
    '\tint mac_id, awdl_lmac = -1;\n'
    '\tint max_mac_rings = wlan_cfg_get_num_mac_rings(pdev->wlan_cfg_ctx);\n'
    '\tQDF_STATUS status = QDF_STATUS_SUCCESS;\n'
    '\tuint32_t target_type = hal_get_target_type(soc->hal_soc);\n'
    '\tstruct htt_rx_ring_tlv_filter awdl_tlv;',
    1
)

t = t.replace(
    '\t\tstruct dp_mon_mac *mon = dp_get_mon_mac(pdev, 0);\n'
    '\t\tstruct dp_vdev *vdev;\n'
    '\n'
    '\t\tif ((soc->mon_flags & QDF_MONITOR_FLAG_OTHER_BSS) && mon) {\n'
    '\t\t\tvdev = READ_ONCE(mon->mvdev);\n'
    '\t\t\tif (vdev) {\n'
    '\t\t\t\tawdl_lmac = READ_ONCE(vdev->lmac_id);\n'
    '\t\t\t\tif (srng_type == DP_MON_FILTER_SRNG_TYPE_RXDMA_BUF &&\n'
    '\t\t\t\t    !soc->wlan_cfg_ctx->rxdma1_enable &&\n'
    '\t\t\t\t    target_type == TARGET_TYPE_PEACH) {',
    '\t\tstruct dp_mon_pdev *mon = pdev->monitor_pdev;\n'
    '\t\tstruct dp_vdev *vdev;\n'
    '\n'
    '\t\tif ((soc->mon_flags & QDF_MONITOR_FLAG_OTHER_BSS) && mon) {\n'
    '\t\t\tvdev = READ_ONCE(mon->mvdev);\n'
    '\t\t\tif (vdev) {\n'
    '\t\t\t\tawdl_lmac = READ_ONCE(vdev->lmac_id);\n'
    '\t\t\t\tif (srng_type == DP_MON_FILTER_SRNG_TYPE_RXDMA_BUF &&\n'
    '\t\t\t\t    !soc->wlan_cfg_ctx->rxdma1_enable &&\n'
    '\t\t\t\t    target_type == TARGET_TYPE_QCA6490) {',
    1
)

t = t.replace(
    '\t\tcase DP_MON_FILTER_SRNG_TYPE_RXDMA_BUF:\n'
    '\t\t\thal_ring_hdl = pdev->rx_mac_buf_ring[lmac_id].hal_srng;\n'
    '\t\t\thal_ring_type = RXDMA_BUF;\n'
    '\t\t\tring_buf_size = RX_DATA_BUFFER_SIZE;\n'
    '\t\t\tbreak;',
    '\t\tcase DP_MON_FILTER_SRNG_TYPE_RXDMA_BUF:\n'
    '\t\t\thal_ring_hdl = pdev->rx_mac_buf_ring[lmac_id].hal_srng;\n'
    '\t\t\thal_ring_type = RXDMA_BUF;\n'
    '\t\t\tring_buf_size = RX_DATA_BUFFER_SIZE;\n'
    '\t\t\tif (awdl_lmac >= 0 && target_type == TARGET_TYPE_QCA6490 &&\n'
    '\t\t\t    !soc->wlan_cfg_ctx->rxdma1_enable &&\n'
    '\t\t\t    hdd_awdl_mon_regular_rx()) {\n'
    '\t\t\t\thal_ring_hdl = dp_get_rxdma_ring(pdev, lmac_id)->hal_srng;\n'
    '\t\t\t\tring_buf_size = wlan_cfg_rx_buffer_size(soc->wlan_cfg_ctx);\n'
    '\t\t\t}\n'
    '\t\t\tbreak;',
    1
)

p.write_text(t)
print('PORT_AWDL_S23_OK')
