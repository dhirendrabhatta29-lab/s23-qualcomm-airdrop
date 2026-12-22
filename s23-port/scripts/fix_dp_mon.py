from pathlib import Path

p = Path('/home/dhire/s23-airdrop-build/src/wlan-awdl/qca-wifi-host-cmn/dp/wifi3.0/monitor/dp_mon_filter.c')
t = p.read_text()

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

if 'static QDF_STATUS\ndp_mon_awdl_preserve_sta_offsets' not in t:
    idx = t.index('dp_mon_ht2_rx_ring_cfg(')
    line_start = t.rfind('\n', 0, idx)
    prev_line_start = t.rfind('\n', 0, line_start) + 1
    t = t[:prev_line_start] + helpers + t[prev_line_start:]

t = t.replace('wlan_cfg_rx_buffer_size(soc->wlan_cfg_ctx)', 'RX_DATA_BUFFER_SIZE')
p.write_text(t)
print('DP_MON_FILTER_FIXED')
