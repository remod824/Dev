/* NexaDev mobile navigation repair. Loaded after the bundled app.js. */
(() => {
  const rail = document.getElementById('navRail');
  const menu = document.getElementById('mobileMenu');
  if (!rail || !menu) return;

  const scrim = document.createElement('button');
  scrim.type = 'button';
  scrim.id = 'navScrim';
  scrim.className = 'nav-scrim';
  scrim.setAttribute('aria-label', 'Закрыть меню');
  document.body.appendChild(scrim);

  const sync = () => {
    const open = rail.classList.contains('open');
    scrim.classList.toggle('visible', open);
    menu.setAttribute('aria-expanded', String(open));
    const active = document.querySelector('.nav-item.active')?.dataset.view || 'home';
    document.querySelectorAll('[data-mobile-view]').forEach(button => {
      button.classList.toggle('active', button.dataset.mobileView === active);
    });
  };

  rail.classList.remove('open');
  scrim.addEventListener('click', () => rail.classList.remove('open'));
  rail.querySelectorAll('.nav-item, .nav-project').forEach(button => {
    button.addEventListener('click', () => rail.classList.remove('open'));
  });
  menu.addEventListener('click', () => requestAnimationFrame(sync));
  document.querySelectorAll('[data-mobile-view]').forEach(button => {
    button.addEventListener('click', () => requestAnimationFrame(sync));
  });
  new MutationObserver(sync).observe(rail, { attributes: true, attributeFilter: ['class'] });
  window.addEventListener('resize', () => {
    if (window.innerWidth > 680) rail.classList.remove('open');
    sync();
  });
  document.addEventListener('keydown', event => {
    if (event.key === 'Escape') rail.classList.remove('open');
  });
  sync();
})();
