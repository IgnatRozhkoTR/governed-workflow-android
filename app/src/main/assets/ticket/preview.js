// Mirrors the web panel's admin.html marked setup and js/ticket-preview.js. ticket-markdown.js is a verbatim copy.
(function() {
  'use strict';

  var HTTP_LINK = /^https?:\/\/[^\/\s\\<>"?#]+[^\s\\<>"]*$/i;

  marked.use({
    extensions: [{
      name: 'literalTilde',
      level: 'inline',
      start: function(src) { var i = src.indexOf('~'); return i < 0 ? undefined : i; },
      tokenizer: function(src) {
        if (src.charAt(0) === '~' && src.charAt(1) !== '~') return { type: 'literalTilde', raw: '~', text: '~' };
        return undefined;
      },
      renderer: function() { return '~'; }
    }]
  });

  function isHttpLink(url) {
    if (!HTTP_LINK.test(url)) return false;
    try { return !!new URL(url); } catch (e) { return false; }
  }

  // Images cannot load without network access, so a web image becomes a link that opens outside the app.
  function replaceImage(image) {
    var source = image.getAttribute('src') || '';
    var stand = document.createElement(isHttpLink(source) && !image.closest('a') ? 'a' : 'span');
    if (stand.tagName === 'A') stand.setAttribute('href', source);
    stand.textContent = 'Image: ' + (image.getAttribute('alt') || source);
    image.replaceWith(stand);
  }

  function sanitized(markdown) {
    var fragment = DOMPurify.sanitize(marked.parse(markdown, { breaks: true, gfm: true }), {
      RETURN_DOM_FRAGMENT: true,
      FORBID_TAGS: ['style', 'form'],
      FORBID_ATTR: ['style']
    });
    fragment.querySelectorAll('a[href]').forEach(function(link) {
      var href = link.getAttribute('href');
      if (!isHttpLink(href) && !/^mailto:/i.test(href)) link.removeAttribute('href');
    });
    fragment.querySelectorAll('img').forEach(replaceImage);
    return fragment;
  }

  function showPlain(source) {
    var plain = document.createElement('pre');
    plain.textContent = source;
    document.getElementById('content').replaceChildren(plain);
  }

  window.gwPreview = function(source, colors) {
    Object.keys(colors).forEach(function(name) { document.documentElement.style.setProperty('--' + name, colors[name]); });
    try {
      var converted = TicketMarkdown.convert(source);
      document.getElementById('content').replaceChildren(sanitized(converted.markdown));
      return converted.notice;
    } catch (error) {
      console.error('Preview failed: ' + error);
      showPlain(source);
      return 'failed';
    }
  };
})();
