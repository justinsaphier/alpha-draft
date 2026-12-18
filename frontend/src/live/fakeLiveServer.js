import { vi } from 'vitest';

// Test helper (not used by the app): a stand-in for fetch that records each request and lets the
// test answer it, including a streamed body the test writes Server-Sent Events into.

function streamBody() {
  const encoder = new TextEncoder();
  const chunks = [];
  let waiting = null;
  let finished = false;
  let failure = null;

  function settle() {
    if (!waiting) {
      return;
    }
    const { resolve, reject } = waiting;
    if (chunks.length > 0) {
      waiting = null;
      resolve({ done: false, value: chunks.shift() });
    } else if (failure) {
      waiting = null;
      reject(failure);
    } else if (finished) {
      waiting = null;
      resolve({ done: true, value: undefined });
    }
  }

  return {
    reader: {
      read() {
        return new Promise((resolve, reject) => {
          waiting = { resolve, reject };
          settle();
        });
      },
    },
    write(text) {
      chunks.push(encoder.encode(text));
      settle();
    },
    end() {
      finished = true;
      settle();
    },
    fail(error) {
      failure = error;
      settle();
    },
  };
}

// One Server-Sent Event as Spring's SseEmitter writes it.
export function sse(event, data) {
  return `event:${event}\ndata:${JSON.stringify(data)}\n\n`;
}

export function createFakeServer() {
  const calls = [];

  const fetch = vi.fn((url, init = {}) => new Promise((resolve, reject) => {
    const call = { url: new URL(url), init, aborted: false, body: null };
    call.respond = resolve;
    call.reject = reject;
    init.signal?.addEventListener('abort', () => {
      call.aborted = true;
      const error = new DOMException('The operation was aborted.', 'AbortError');
      reject(error);
      call.body?.fail(error);
    });
    calls.push(call);
  }));

  return {
    fetch,
    calls,
    last: () => calls[calls.length - 1],

    // Answers with an open event stream; write events into the returned body.
    openStream(call) {
      const body = streamBody();
      call.body = body;
      call.respond({ ok: true, status: 200, headers: new Headers({ 'Content-Type': 'text/event-stream' }),
        body: { getReader: () => body.reader } });
      return body;
    },

    respondJson(call, data) {
      call.respond({ ok: true, status: 200, headers: new Headers({ 'Content-Type': 'application/json' }),
        body: null, json: async () => data });
    },

    respondStatus(call, status, headers = {}) {
      call.respond({ ok: false, status, headers: new Headers(headers), body: null,
        json: async () => ({ message: `HTTP ${status}` }) });
    },
  };
}
