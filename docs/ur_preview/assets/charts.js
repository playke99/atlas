(function() {
  var style = getComputedStyle(document.documentElement);
  var font = style.getPropertyValue('--font').trim();
  var ink = style.getPropertyValue('--ink').trim();
  var muted = style.getPropertyValue('--muted').trim();
  var rule = style.getPropertyValue('--rule').trim();
  var surface = style.getPropertyValue('--surface').trim();
  var bg2 = style.getPropertyValue('--bg2').trim();
  var accent = style.getPropertyValue('--accent').trim();
  var accentSoft = style.getPropertyValue('--accent-soft').trim();

  mermaid.initialize({
    startOnLoad: true,
    theme: 'neutral',
    securityLevel: 'loose',
    flowchart: {
      htmlLabels: true,
      curve: 'linear',
      useMaxWidth: true,
      padding: 14
    },
    themeVariables: {
      fontFamily: font,
      fontSize: '15px',
      primaryColor: surface,
      primaryTextColor: ink,
      primaryBorderColor: accent,
      lineColor: muted,
      secondaryColor: accentSoft,
      tertiaryColor: bg2,
      clusterBkg: bg2,
      clusterBorder: rule,
      edgeLabelBackground: surface,
      nodeTextColor: ink
    }
  });
})();
