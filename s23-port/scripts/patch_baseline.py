from pathlib import Path

# 1. pld_pcie.h: stub cnss_update_time_sync_period / cnss_reset_time_sync_period
p = Path('/home/dhire/s23-airdrop-build/src/wlan-baseline/qcacld-3.0/core/pld/src/pld_pcie.h')
t = p.read_text()
t = t.replace('cnss_update_time_sync_period(dev, val);', '(void)dev; (void)val;')
t = t.replace('cnss_reset_time_sync_period(dev);', '(void)dev;')
p.write_text(t)

# 2. qdf_nbuf.c: redirect __qdf_nbuf_page_frag_alloc to __qdf_nbuf_alloc
p2 = Path('/home/dhire/s23-airdrop-build/src/wlan-baseline/qca-wifi-host-cmn/qdf/linux/src/qdf_nbuf.c')
t2 = p2.read_text()
sig = 'struct sk_buff *\n__qdf_nbuf_page_frag_alloc('
idx = t2.index(sig)
brace = t2.index('{', idx)
end = t2.index('\n}\n', brace) + 3
replacement = (
    'struct sk_buff *\n'
    '__qdf_nbuf_page_frag_alloc(qdf_device_t osdev, size_t size, int reserve,\n'
    '\t\t\t   int align, __qdf_frag_cache_t *pf_cache,\n'
    '\t\t\t   const char *func, uint32_t line)\n'
    '{\n'
    '\t(void)pf_cache;\n'
    '\treturn __qdf_nbuf_alloc(osdev, size, reserve, align, 0, func, line);\n'
    '}\n'
)
t2 = t2[:idx] + replacement + t2[end:]
p2.write_text(t2)

# 3. cfg80211.h: add 1 trailing pointer so sizeof(struct cfg80211_ops) == 1096 matching stock S23
p3 = Path('/home/dhire/s23-airdrop-build/src/kernel/include/net/cfg80211.h')
t3 = p3.read_text()
if '__s23_trailing_pad' not in t3:
    idx = t3.index('struct cfg80211_ops {')
    end = t3.index('};', idx)
    t3 = t3[:end] + '\tvoid (*__s23_trailing_pad)(void);\n' + t3[end:]
    p3.write_text(t3)

print('PATCHED_OK')
