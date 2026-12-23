const root = document.documentElement;
const btn = document.querySelector('.theme');
btn.onclick = () => {
  const dark = root.dataset.theme !== 'dark';
  root.dataset.theme = dark ? 'dark' : '';
  btn.textContent = dark ? 'Warm archival light' : 'Matte dark void';
};
document.querySelectorAll('.ch li').forEach(li => li.onclick = () => {
  document.querySelectorAll('.ch li').forEach(x => x.classList.remove('on'));
  li.classList.add('on');
});
document.querySelectorAll('.tg').forEach(t => t.onclick = () => t.classList.toggle('off'));
document.querySelectorAll('.seg').forEach(s => s.onclick = e => {
  if (e.target.tagName !== 'BUTTON') return;
  s.querySelectorAll('button').forEach(b => b.classList.remove('on'));
  e.target.classList.add('on');
});

const row = document.querySelector('.row');
const fit = () => { row.style.zoom = Math.min(1, (innerWidth - 64) / 1700); };
fit(); addEventListener('resize', fit);
