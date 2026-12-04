import {cents, createSeatPlan, markSelected, money, readSeatInventory, seatButton} from './seat-map.js';

const form = document.querySelector('#held-seat-change');
const inventory = readSeatInventory(document.querySelector('[data-seat-inventory]'));
const quotes = new Map([...document.querySelector('#held-seat-quotes').content.querySelectorAll('[data-id]')]
  .map(entry => [entry.dataset.id, entry.dataset]));
const map = form.querySelector('[data-seat-map]');
const submit = form.querySelector('button[type="submit"]');
const pairButtons = [...form.querySelectorAll('[data-seat-pair]')];
const nearby = inventory.find(seat => quotes.get(seat.id)?.nearby === 'true');
let selected = new Set();

function showSelection(label, fareLabel, data, pair = null) {
  form.elements.quotedFare.value = data.fare;
  form.querySelector('[data-held-seat-choice]').textContent = label;
  form.querySelector('[data-held-seat-price]').textContent = `${fareLabel} ${money(cents(data.fare))}`;
  form.querySelector('[data-held-seat-total]').textContent = `Tổng tiền sau khi đổi ${money(cents(data.total))}`;
  for (const button of pairButtons) button.setAttribute('aria-pressed', String(button === pair));
  markSelected(map, selected);
  submit.textContent = pair ? 'Xác nhận đổi cả hai' : 'Xác nhận đổi ghế';
  submit.disabled = false;
}

function choose(number) {
  const seat = inventory.find(item => item.number === number && item.available);
  const quote = seat && quotes.get(seat.id);
  if (!quote) return;
  selected = new Set([number]);
  form.elements.replacementId.value = seat.id;
  form.elements.previousCompanionSeatId.value = '';
  form.elements.companionReplacementId.value = '';
  showSelection(number, 'Thành tiền của hành khách', quote);
}

const plan = createSeatPlan(form, (seat, label = seat.number, showBasePrice = false) =>
  seatButton(seat, label, showBasePrice, {money, choose, nearby: quotes.get(seat.id)?.nearby === 'true'}),
() => markSelected(map, selected));
const legend = form.querySelector('[data-nearby-legend]');
if (legend) legend.hidden = !nearby;
const noNearby = form.querySelector('[data-no-nearby-seat]');
if (noNearby) noNearby.hidden = Boolean(nearby) || quotes.size === 0;
plan.render(form.dataset.transport === 'AIR', inventory, nearby?.number || form.dataset.companionSeat);

for (const button of pairButtons) {
  button.addEventListener('click', () => {
    const pair = button.dataset;
    selected = new Set([pair.childSeat, pair.companionSeat]);
    form.elements.replacementId.value = pair.childId;
    form.elements.previousCompanionSeatId.value = form.dataset.companionSeatId;
    form.elements.companionReplacementId.value = pair.companionId;
    plan.showCoachWith(pair.childSeat);
    const label = `${form.dataset.childName} · ${pair.childSeat} / ${form.dataset.companionName} · ${pair.companionSeat}`;
    showSelection(label, 'Thành tiền các vé đổi chỗ', pair, button);
  });
}
