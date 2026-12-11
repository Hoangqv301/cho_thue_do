// Service worker tối thiểu để cài app lên màn hình chính (PWA). Không cache dữ liệu: luôn lấy từ máy chủ.
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (e) => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', () => {});
