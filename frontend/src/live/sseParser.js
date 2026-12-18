// Turns text chunks of a text/event-stream response into events, the way a browser's EventSource
// reads them (https://html.spec.whatwg.org/multipage/server-sent-events.html). The live client
// reads the stream with fetch because EventSource cannot send an Authorization header.
//
// onEvent gets { event, data } with event defaulting to "message"; comment lines (the server's
// heartbeats) go to onComment. Chunks may split lines, or a CRLF, anywhere.
export function createSseParser(onEvent, onComment = () => {}) {
  let buffer = '';
  let name = '';
  let data = [];

  function dispatch() {
    if (data.length > 0) {
      onEvent({ event: name || 'message', data: data.join('\n') });
    }
    name = '';
    data = [];
  }

  function readLine(line) {
    if (line === '') {
      dispatch();
      return;
    }
    if (line.startsWith(':')) {
      onComment(line.slice(1).trimStart());
      return;
    }
    const colon = line.indexOf(':');
    const field = colon === -1 ? line : line.slice(0, colon);
    let value = colon === -1 ? '' : line.slice(colon + 1);
    if (value.startsWith(' ')) {
      value = value.slice(1);
    }
    if (field === 'event') {
      name = value;
    } else if (field === 'data') {
      data.push(value);
    }
    // id and retry are not used: the client reconnects on its own schedule and gets a fresh snapshot.
  }

  return {
    push(chunk) {
      buffer += chunk;
      let start = 0;
      for (let i = 0; i < buffer.length; i += 1) {
        const ch = buffer[i];
        if (ch !== '\n' && ch !== '\r') {
          continue;
        }
        if (ch === '\r' && i === buffer.length - 1) {
          break; // maybe the first half of a CRLF: wait for the next chunk
        }
        readLine(buffer.slice(start, i));
        if (ch === '\r' && buffer[i + 1] === '\n') {
          i += 1;
        }
        start = i + 1;
      }
      buffer = buffer.slice(start);
    },
    // The stream ended. An event without its closing blank line is dropped, as EventSource does.
    end() {
      buffer = '';
      name = '';
      data = [];
    },
  };
}
