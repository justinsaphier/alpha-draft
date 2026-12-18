import { expect, test } from 'vitest';
import { createSseParser } from './sseParser.js';

function collect() {
  const events = [];
  const comments = [];
  const parser = createSseParser((event) => events.push(event), (comment) => comments.push(comment));
  return { parser, events, comments };
}

test('reads named events with JSON data, as the server writes them', () => {
  const { parser, events } = collect();

  parser.push('event:snapshot\ndata:{"quotes":[]}\n\nevent:quotes\ndata:{"quotes":[1]}\n\n');

  expect(events).toEqual([
    { event: 'snapshot', data: '{"quotes":[]}' },
    { event: 'quotes', data: '{"quotes":[1]}' },
  ]);
});

test('chunks may split lines and events anywhere, even inside a CRLF', () => {
  const { parser, events } = collect();

  for (const ch of 'event: quotes\r\ndata: {"a":1}\r\n\r\nevent:status\r') {
    parser.push(ch);
  }
  parser.push('\ndata:{}\r\n\r\n');

  expect(events).toEqual([
    { event: 'quotes', data: '{"a":1}' },
    { event: 'status', data: '{}' },
  ]);
});

test('accepts LF, CRLF and CR line ends', () => {
  const { parser, events } = collect();

  parser.push('data:a\r\rdata:b\n\ndata:c\r\n\r\n');

  expect(events.map((e) => e.data)).toEqual(['a', 'b', 'c']);
});

test('joins data lines, strips one leading space and names unnamed events "message"', () => {
  const { parser, events } = collect();

  parser.push('data:  two spaces\ndata:line two\nid:7\nretry:100\nfoo:bar\n\n');

  expect(events).toEqual([{ event: 'message', data: ' two spaces\nline two' }]);
});

test('comments are heartbeats, not events, and an event without data is dropped', () => {
  const { parser, events, comments } = collect();

  parser.push(':hb\n\nevent:status\n\n: hello\n\n');

  expect(events).toEqual([]);
  expect(comments).toEqual(['hb', 'hello']);
});

test('an event the stream ended in the middle of is dropped', () => {
  const { parser, events } = collect();

  parser.push('event:quotes\ndata:{"x":1}\n');
  parser.end();
  parser.push('data:next\n\n');

  expect(events).toEqual([{ event: 'message', data: 'next' }]);
});
