import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import test from 'node:test';
import vm from 'node:vm';

const workerSource = await readFile(
  fileURLToPath(new URL('../public/notification-sw.js', import.meta.url)),
  'utf8',
);

function createWorker(windowClients) {
  const handlers = new Map();
  const notifications = [];
  const self = {
    addEventListener: (type, listener) => handlers.set(type, listener),
    clients: {
      matchAll: async () => windowClients,
      openWindow: async () => undefined,
    },
    registration: {
      showNotification: async (title, options) => notifications.push({ title, options }),
    },
  };
  vm.runInNewContext(workerSource, { self });
  return {
    notifications,
    async push(payload) {
      let completed;
      handlers.get('push')({
        data: { json: () => payload },
        waitUntil: (promise) => { completed = promise; },
      });
      await completed;
    },
  };
}

test('shows a push notification when the ConnectHub tab is hidden or minimized', async () => {
  const worker = createWorker([{ focused: false, visibilityState: 'hidden' }]);

  await worker.push({ title: 'Message from Alex', body: 'Hello', conversationId: 42 });

  assert.equal(worker.notifications.length, 1);
  assert.equal(worker.notifications[0].title, 'Message from Alex');
  assert.equal(worker.notifications[0].options.data.conversationId, 42);
});

test('does not interrupt a focused, visible ConnectHub tab', async () => {
  const worker = createWorker([{ focused: true, visibilityState: 'visible' }]);

  await worker.push({ title: 'Message from Alex', body: 'Hello', conversationId: 42 });

  assert.equal(worker.notifications.length, 0);
});

test('shows a notification when the ConnectHub window is visible but unfocused', async () => {
  const worker = createWorker([{ focused: false, visibilityState: 'visible' }]);

  await worker.push({ title: 'Message from Alex', body: 'Hello', conversationId: 42 });

  assert.equal(worker.notifications.length, 1);
});
