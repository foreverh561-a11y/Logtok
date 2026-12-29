/* Experimental DOM adapter. Selectors are hypotheses, not verified TikTok selectors.
   Read only rendered message text; no cookies, tokens, private APIs, or network calls. */
(() => {
  const result = {status:'unsupported', conversation:'', messages:[]};
  if (location.protocol !== 'https:' || location.hostname !== 'www.tiktok.com' || !/^\/messages\/?$/.test(location.pathname)) {
    result.status='not-messages'; return result;
  }
  const visible = e => !!e && e.getClientRects().length > 0 && getComputedStyle(e).visibility === 'visible' && getComputedStyle(e).display !== 'none' && !e.closest('[aria-hidden="true"], [hidden]');
  const roots = Array.from(document.querySelectorAll('[data-conversation-id][data-e2e="chat-message-list"], [data-conversation-id][data-e2e="message-list"]')).filter(visible);
  if (roots.length !== 1) return result;
  const root = roots[0];
  const conversation = root.getAttribute('data-conversation-id') || '';
  if (!conversation || conversation.length > 256) return result;
  result.conversation = conversation;
  const rows = Array.from(root.querySelectorAll('[data-message-id]')).filter(visible);
  const seen = new Set();
  for (const row of rows.slice(0, 300)) {
    if (row.closest('[data-ephemeral="true"], [data-view-once="true"], [data-disappearing="true"]')) continue;
    const id = row.getAttribute('data-message-id') || '';
    if (!id || id.length > 256 || seen.has(id)) continue;
    const state = row.getAttribute('data-message-status');
    if (state === 'recalled' || state === 'unsent') {
      result.messages.push({id,kind:'recalled',text:''}); seen.add(id); continue;
    }
    const body = row.querySelector('[data-e2e="message-text"], [data-e2e="chat-message-text"]');
    if (!visible(body)) continue;
    const text = (body.innerText || '').trim();
    if (!text || text.length > 16000) continue;
    result.messages.push({id,kind:'text',text}); seen.add(id);
  }
  result.status = result.messages.length ? 'ready' : 'no-supported-messages';
  return result;
})()
