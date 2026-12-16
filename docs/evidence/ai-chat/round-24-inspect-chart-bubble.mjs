const space = await taskSpace(1);
const page = space.page("p1");
const info = await page.evaluate(() => ({
  messages: [...document.querySelectorAll('.assistant-message')].map(node => ({
    cls: node.className,
    text: node.innerText?.slice(0, 1100),
    html: node.classList.contains('is-chart') ? node.innerHTML.slice(0, 1800) : undefined,
    rect: node.getBoundingClientRect().toJSON(),
  })),
  chartHeadings: [...document.querySelectorAll('.assistant-chart-heading')].map(node => node.innerText),
  chartCanvases: document.querySelectorAll('.assistant-chart-canvas canvas').length,
  chartTables: document.querySelectorAll('.assistant-chart-table').length,
  scroll: (() => { const n=document.querySelector('.assistant-messages'); return n && {top:n.scrollTop,height:n.clientHeight,total:n.scrollHeight}; })(),
  switch: document.querySelector('.el-switch__input')?.checked,
}));
console.log(info);
