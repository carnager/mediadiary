'use strict';

// Interface texts. English is written in the code and is also the key of each
// translation. The server sends the page with the language of the account and,
// except for English, loads /<language>.js first, which fills `translation`.
//
//   html`<b>Text</b>`       static text in a page template translates itself
//   tr('Text')              any other text
//   tr`Copy of ${name}`     with values: the key is "Copy of {0}"
//   plural(n, 'episode')    the translation is a list with singular and plural
//
// "go test ./web" lists texts without a translation.
const texts = typeof translation === 'undefined' ? {} : { ...translation.text, ...translation.dynamic };
const uiLang = document.documentElement.lang || 'en';
// Dates and numbers keep the region the browser asks for, such as en-GB.
const locale = (navigator.languages || []).find(l => l.split('-')[0] === uiLang) || (uiLang === 'en' ? undefined : uiLang);

const wordIn = key => Object.hasOwn(texts, key) ? [texts[key]].flat()[0] : null;
function tr(key, ...values) {
  if (Array.isArray(key)) key = key.reduce((out, part, i) => out + '{' + (i - 1) + '}' + part);
  return (wordIn(key) ?? key).replace(/\{(\d)\}/g, (all, i) => i in values ? values[i] : all);
}

// Dates in labels from the server, such as "Week 3 · 12 Jan – 18 Jan 2026".
const months = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
const weekdays = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
function trLabel(label) {
  if (uiLang === 'en') return label;
  const known = wordIn(label);
  if (known) return known;
  const names = (list, options, date) => list.flatMap((name, i) => [[name, 'long'], [name.slice(0, 3), 'short']].map(([key, width]) =>
    [key, new Intl.DateTimeFormat(uiLang, { [options]: width, timeZone: 'UTC' }).format(date(i)).replace('.', '')]));
  trLabel.names ??= new Map([
    ...names(weekdays, 'weekday', i => Date.UTC(2024, 0, i + 1)), ...names(months, 'month', i => Date.UTC(2024, i, 1)),
  ]);
  return label
    .replace(/(\d+)(?= [A-Z][a-z]{2})/g, uiLang === 'de' ? '$1.' : '$1')
    .replace(/^Week (\d+)/, (_, n) => tr`Week ${n}`)
    .replace(/^Last (\d+) days$/, (_, n) => tr`Last ${n} days`)
    .replace(/^(\d{4})s$/, (_, n) => tr`${n}s`)
    .replace(/\b(from|until)\b/g, word => tr(word))
    .replace(/[A-Z][a-z]{2,}/g, word => trLabel.names.get(word) ?? word);
}

// Translate the static text of a template. Values are marked as \0index\0, so
// a translation can put them in another order.
function trPhrase(source, escape) {
  const [, before, core, after] = source.match(/^(\s*)([^]*?)(\s*)$/);
  const values = [];
  const key = core.replace(/\s+/g, ' ').replace(/\0(\d+)\0/g, (_, i) => `{${values.push(i) - 1}}`).replaceAll('&amp;', '&');
  const word = wordIn(key);
  return word === null ? source : before + escape(word).replace(/\{(\d)\}/g, (_, i) => `\0${values[i]}\0`) + after;
}
function trMarkup(source, escape) {
  const attribute = (_, name, value) => `${name}="${trPhrase(value, escape)}"`;
  return source.replace(/(<[^>]*>?)|[^<]+/g, (part, tag) => tag
    ? tag.replace(/(\b(?:title|placeholder|aria-label|alt))="([^"]+)"/g, attribute)
    : part.split(/(\s*·\s*)/).map((text, i) => i % 2 ? text : trPhrase(text, escape)).join(''));
}
const templates = new WeakMap();
// Returns the text around the values and the order in which these appear.
function trTemplate(strings, escape) {
  let found = templates.get(strings);
  if (!found) {
    const parts = trMarkup(strings.reduce((out, part, i) => out + `\0${i - 1}\0` + part), escape).split('\0');
    found = { text: parts.filter((_, i) => i % 2 === 0), order: parts.filter((_, i) => i % 2) };
    templates.set(strings, found);
  }
  return found;
}

// The parts of the page that are not rendered by a script.
if (uiLang !== 'en') {
  const walk = document.createTreeWalker(document.body, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT);
  while (walk.nextNode()) {
    const node = walk.currentNode;
    if (node.nodeType === Node.TEXT_NODE) node.data = trPhrase(node.data, s => s);
    else for (const name of ['title', 'placeholder', 'aria-label']) {
      if (node.hasAttribute(name)) node.setAttribute(name, tr(node.getAttribute(name)));
    }
  }
}
