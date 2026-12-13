 self.addEventListener('install', (event) => {
  event.waitUntil(self.skipWaiting());
});

self.addEventListener('activate', (event) => {
  event.waitUntil(self.clients.claim());
});

self.addEventListener('push', (event) => {
  let payload = {};
  try {
    payload = event.data?.json() ?? {};
  } catch {
    payload = { body: event.data?.text() ?? 'You have a new message.' };
  }
  event.waitUntil((async () => {
    const windows = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    if (windows.some((client) => client.visibilityState === 'visible')) return;
    await self.registration.showNotification(payload.title || 'New ConnectHub message', {
      body: payload.body || 'You have a new message.',
      tag: payload.conversationId ? `connecthub-conversation-${payload.conversationId}` : 'connecthub-message',
      icon: '/notification-icon.svg',
      badge: '/notification-icon.svg',
      data: { conversationId: payload.conversationId },
      renotify: true,
    });
  })());
});

self.addEventListener('notificationclick', (event) => {
  const conversationId = event.notification.data?.conversationId;
  event.notification.close();
  event.waitUntil((async () => {
    const clientsList = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    for (const client of clientsList) {
      if ('focus' in client) {
        await client.focus();
        client.postMessage({ type: 'OPEN_CONNECTHUB_CHAT', conversationId });
        return;
      }
    }
    await self.clients.openWindow('/home');
  })());
});
