// Tiện ích chung cho app quản lý cho thuê đồ.
(function () {
  'use strict';

  const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
  const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;

  function parseMoney(s) {
    if (!s) return 0;
    const neg = String(s).trim().startsWith('-');
    const n = parseInt(String(s).replace(/[^0-9]/g, ''), 10) || 0;
    return neg ? -n : n;
  }
  function fmt(n) { return (n < 0 ? '-' : '') + Math.abs(n).toString().replace(/\B(?=(\d{3})+(?!\d))/g, '.') + 'đ'; }
  window.App = { parseMoney, fmt };

  // ---- ô tiền: hiển thị phân cách hàng nghìn khi rời ô
  document.querySelectorAll('input.money').forEach((el) => {
    const pretty = () => { if (el.value.trim() !== '') el.value = parseMoney(el.value).toString().replace(/\B(?=(\d{3})+(?!\d))/g, '.'); };
    el.addEventListener('blur', pretty);
    pretty();
  });

  // ---- xác nhận trước khi gửi
  document.querySelectorAll('form[data-confirm]').forEach((f) => {
    f.addEventListener('submit', (e) => { if (!confirm(f.dataset.confirm)) e.preventDefault(); });
  });

  // ---- copy nội dung (tin nhắn Zalo bán tự động)
  document.querySelectorAll('[data-copy]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const src = document.getElementById(btn.dataset.copy);
      const text = src.value ?? src.textContent;
      try { await navigator.clipboard.writeText(text); } catch (e) { src.select?.(); document.execCommand('copy'); }
      const old = btn.textContent; btn.textContent = 'Đã copy ✓'; setTimeout(() => (btn.textContent = old), 1500);
    });
  });

  // ---- tạo đơn: gợi ý tiền thuê và cọc giữ chỗ theo các bản đã chọn
  const formDon = document.getElementById('form-don');
  if (formDon) {
    const soNgay = parseInt(formDon.dataset.songay, 10) || 1;
    const pt = parseInt(formDon.dataset.cocpt, 10) || 0;
    const update = () => {
      let gia = 0; let n = 0;
      formDon.querySelectorAll('input[name="ban"]:checked').forEach((c) => { gia += parseInt(c.dataset.gia, 10) || 0; n++; });
      const giam = parseMoney(formDon.querySelector('[name=giamGia]')?.value);
      const phu = parseMoney(formDon.querySelector('[name=phuThu]')?.value);
      const tong = Math.max(0, gia * soNgay + phu - giam);
      document.getElementById('tong-thue').textContent = fmt(tong);
      document.getElementById('so-mon').textContent = n;
      document.getElementById('goi-y-coc').textContent = fmt(Math.round(tong * pt / 100));
    };
    formDon.addEventListener('change', update);
    formDon.addEventListener('input', update);
    update();
    document.getElementById('dung-goi-y-coc')?.addEventListener('click', () => {
      formDon.querySelector('[name=cocGiuCho]').value = parseMoney(document.getElementById('goi-y-coc').textContent);
    });
  }

  // ---- trả đồ: gợi ý phí theo tình trạng và tính đối soát trực tiếp (mục 4.4)
  const formTra = document.getElementById('form-tra');
  if (formTra) {
    const coc = parseInt(formTra.dataset.coc, 10) || 0;
    const thueThieu = parseInt(formTra.dataset.thuethieu, 10) || 0;
    formTra.querySelectorAll('select[data-ct]').forEach((sel) => {
      sel.addEventListener('change', () => {
        const phi = formTra.querySelector('[name="phi_' + sel.dataset.ct + '"]');
        const gt = parseInt(sel.dataset.gtt, 10) || 0;
        if (sel.value === 'Hong nang' || sel.value === 'Mat') phi.value = gt;
        else if (sel.value === 'Binh thuong') phi.value = 0;
        calc();
      });
    });
    const thuThem = formTra.querySelector('[name=thuThem]');
    let thuThemTouched = false;
    thuThem.addEventListener('input', () => { thuThemTouched = true; });
    function calc() {
      let hong = 0;
      formTra.querySelectorAll('input[name^="phi_"]').forEach((i) => { hong += parseMoney(i.value); });
      const tre = parseMoney(formTra.querySelector('[name=phiTre]').value);
      const vs = parseMoney(formTra.querySelector('[name=phiVeSinh]').value);
      const phaiThu = tre + hong + vs + thueThieu;
      const tru = Math.min(coc, phaiThu);
      const du = coc - tru;
      const thieu = phaiThu - tru;
      document.getElementById('s-tre').textContent = fmt(tre);
      document.getElementById('s-hong').textContent = fmt(hong);
      document.getElementById('s-vs').textContent = fmt(vs);
      document.getElementById('s-tong').textContent = fmt(phaiThu);
      document.getElementById('s-tru').textContent = fmt(tru);
      document.getElementById('s-hoan').textContent = fmt(du);
      document.getElementById('s-thieu').textContent = fmt(thieu);
      document.getElementById('row-hoan').style.display = du > 0 ? '' : 'none';
      document.getElementById('row-thieu').style.display = thieu > 0 ? '' : 'none';
      if (!thuThemTouched) thuThem.value = thieu;
    }
    formTra.addEventListener('input', (e) => { if (e.target !== thuThem) calc(); });
    calc();
  }

  // ---- ảnh: chọn file, chụp, dán (Ctrl+V), dán link; nén ở trình duyệt rồi gửi (mục 5.3)
  const up = document.getElementById('anh-upload');
  if (up) {
    const maSp = up.dataset.masp;
    const status = up.querySelector('.status');
    const preview = up.querySelector('.preview');
    const drop = up.querySelector('.drop');
    const NHO_MAX = 44000; // ký tự base64 (1 ô)
    const LON_MAX = 132000; // 3 ô

    function loadImage(src) {
      return new Promise((resolve, reject) => {
        const img = new Image();
        img.onload = () => resolve(img);
        img.onerror = () => reject(new Error('Không đọc được ảnh'));
        img.src = src;
      });
    }
    function compress(img, maxSide, maxChars) {
      const scale = Math.min(1, maxSide / Math.max(img.naturalWidth, img.naturalHeight));
      let w = Math.round(img.naturalWidth * scale); let h = Math.round(img.naturalHeight * scale);
      const canvas = document.createElement('canvas');
      for (let attempt = 0; attempt < 12; attempt++) {
        canvas.width = w; canvas.height = h;
        const ctx = canvas.getContext('2d');
        ctx.fillStyle = '#fff'; ctx.fillRect(0, 0, w, h);
        ctx.drawImage(img, 0, 0, w, h);
        for (let q = 0.85; q >= 0.4; q -= 0.1) {
          const url = canvas.toDataURL('image/jpeg', q);
          if (url.length - url.indexOf(',') - 1 <= maxChars) return url;
        }
        w = Math.round(w * 0.85); h = Math.round(h * 0.85); // giảm kích thước rồi thử lại
      }
      throw new Error('Ảnh quá phức tạp, không nén vừa giới hạn');
    }
    async function handle(src) {
      try {
        status.textContent = 'Đang nén ảnh…';
        const img = await loadImage(src);
        const nho = compress(img, 240, NHO_MAX);
        const lon = compress(img, 900, LON_MAX);
        preview.innerHTML = '<img src="' + nho + '" alt="">';
        status.textContent = 'Đang lưu vào Google Sheet…';
        const res = await fetch('/anh', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', [csrfHeader]: csrfToken },
          body: JSON.stringify({ maSp, mau: up.querySelector('[name=mauAnh]').value, nho, lon }),
        });
        const j = await res.json();
        if (!res.ok) throw new Error(j.loi || 'Lỗi lưu ảnh');
        status.textContent = 'Đã lưu ' + j.ma + '. Đang tải lại…';
        setTimeout(() => location.reload(), 600);
      } catch (e) {
        status.textContent = '⚠ ' + e.message;
      }
    }
    function fromFile(file) {
      if (!file || !file.type.startsWith('image/')) { status.textContent = '⚠ Không phải file ảnh'; return; }
      const r = new FileReader();
      r.onload = () => handle(r.result);
      r.readAsDataURL(file);
    }
    up.querySelectorAll('input[type=file]').forEach((i) => i.addEventListener('change', () => fromFile(i.files[0])));
    document.addEventListener('paste', (e) => {
      const items = e.clipboardData?.items || [];
      for (const it of items) {
        if (it.type.startsWith('image/')) { e.preventDefault(); fromFile(it.getAsFile()); return; }
      }
    });
    drop.addEventListener('dragover', (e) => { e.preventDefault(); drop.classList.add('on'); });
    drop.addEventListener('dragleave', () => drop.classList.remove('on'));
    drop.addEventListener('drop', (e) => { e.preventDefault(); drop.classList.remove('on'); fromFile(e.dataTransfer.files[0]); });
    up.querySelector('.from-link').addEventListener('click', async () => {
      const url = up.querySelector('[name=linkAnh]').value.trim();
      if (!url) return;
      status.textContent = 'Đang tải ảnh từ link…';
      try {
        const res = await fetch('/anh/tu-link', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', [csrfHeader]: csrfToken },
          body: JSON.stringify({ url }),
        });
        const j = await res.json();
        if (!res.ok) throw new Error(j.loi || 'Lỗi tải ảnh');
        handle(j.dataUrl);
      } catch (e) { status.textContent = '⚠ ' + e.message; }
    });
  }

  // ---- PWA
  if ('serviceWorker' in navigator && location.protocol === 'https:') {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
  }
})();
