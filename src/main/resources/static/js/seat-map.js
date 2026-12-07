export const seatOrder = new Intl.Collator('vi', { numeric: true, sensitivity: 'base' });
const currency = new Intl.NumberFormat('vi-VN');

export function cents(value) {
  const amount = String(value ?? 0);
  const [whole, fraction = ''] = amount.replace(/^-/, '').split('.');
  return (amount.startsWith('-') ? -1n : 1n) * (BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0')));
}

export function money(amount) {
  const absolute = amount < 0n ? -amount : amount;
  const fraction = String(absolute % 100n).padStart(2, '0').replace(/0+$/, '');
  return (amount < 0n ? '-' : '') + currency.format(absolute / 100n) + (fraction ? ',' + fraction : '') + ' đ';
}

export function make(tag, className, text) {
  const node = document.createElement(tag);
  node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}

export function readSeatInventory(template) {
  return [...template.content.querySelectorAll('[data-seat]')].map(el => ({
    number: el.dataset.seat,
    id: el.dataset.id,
    fareClass: el.dataset.fareClass,
    fareLabel: el.dataset.fareLabel,
    basePrice: cents(el.dataset.basePrice),
    fee: cents(el.dataset.fee),
    window: el.dataset.window === 'true',
    compartment: Number(el.dataset.berthCompartment),
    tier: Number(el.dataset.berthTier),
    left: el.dataset.berthLeft === 'true',
    section: el.dataset.seatSection,
    index: Number(el.dataset.seatIndex),
    inFare: el.dataset.inFare === 'true',
    available: el.dataset.free === 'true' && el.dataset.inFare === 'true'
  }));
}

export function markSelected(map, numbers) {
  for (const button of map.querySelectorAll('[data-seat]')) {
    button.setAttribute('aria-pressed', String(!button.disabled && numbers.has(button.dataset.seat)));
  }
}

export function seatPriceLabel(seat, showBasePrice) {
  if (showBasePrice) return money(seat.basePrice);
  return (seat.fee > 0n ? '+' : '') + money(seat.fee);
}

export function seatButton(seat, label, showBasePrice, {other, nearby, choose}) {
  const button = make('button', 'seat-option', label);
  button.type = 'button';
  const passenger = other ? Number(other.dataset.passenger) + 1 : null;
  button.disabled = !seat.available || Boolean(other);
  button.dataset.seat = seat.number;
  button.dataset.available = String(!button.disabled);
  if (passenger) button.classList.add('seat-option-party');
  if (!seat.inFare) button.classList.add('seat-option-other-fare');
  if (seat.window) button.classList.add('seat-option-window');
  if (!button.disabled && nearby) button.dataset.seatNearby = '';
  const price = seatPriceLabel(seat, showBasePrice);
  const detail = passenger ? 'HK' + passenger : button.disabled && !showBasePrice ? '—' : price;
  button.append(make('small', '', detail));
  let description = (showBasePrice ? 'Giá cơ bản ' : 'Phí chọn ghế ') + price;
  if (passenger) description = 'Hành khách ' + passenger + ' đã chọn';
  else if (!seat.inFare) description = 'khác hạng hoặc giá vé đã chọn';
  else if (button.disabled) description = 'không khả dụng';
  button.setAttribute('aria-label', [seat.number, seat.window ? 'Cửa sổ' : '', seat.fareLabel, description,
    button.hasAttribute('data-seat-nearby') ? 'Chỗ gần người đi cùng' : ''].filter(Boolean).join(', '));
  button.addEventListener('click', () => choose(seat.number));
  return button;
}

export function createSeatPlan(container, drawSeat, afterDraw) {
  const map = container.querySelector('[data-seat-map]');
  const tabs = container.querySelector('[data-seat-tabs]');
  const trainOverview = container.querySelector('[data-train-overview]');
  let trainCarriages = [];
  let activeCarriage = 0;

  function drawCabin(seats) {
    const rows = new Map();
    const other = [];
    for (const seat of [...seats].sort((a, b) => seatOrder.compare(a.number, b.number))) {
      const match = /^(\d+)([A-F])$/i.exec(seat.number.trim());
      if (!match) { other.push(seat); continue; }
      if (!rows.has(Number(match[1]))) rows.set(Number(match[1]), new Map());
      rows.get(Number(match[1])).set(match[2].toUpperCase(), seat);
    }
    if (rows.size) {
      const columns = ['A', 'B', 'C', '', 'D', 'E', 'F'];
      const cabin = make('section', 'seat-cabin');
      const header = make('div', 'seat-cabin-heading');
      header.append(make('strong', '', 'Đầu máy bay'));
      header.append(make('span', '', rows.size + ' hàng · ' + (seats.length - other.length) + ' ghế'));
      cabin.append(header);
      const guide = make('div', 'seat-plan-row seat-plan-guide');
      columns.forEach(letter => guide.append(make('span', 'seat-plan-label', letter || 'Lối đi')));
      cabin.append(guide);
      const fareCounts = new Map();
      for (const row of rows.values()) {
        for (const seat of row.values()) fareCounts.set(seat.fareClass, (fareCounts.get(seat.fareClass) || 0) + 1);
      }
      const hasDemoExit = rows.size === 8 && fareCounts.get('FIRST') === 2
        && fareCounts.get('BUSINESS') === 8 && fareCounts.get('ECONOMY') === 30;
      let previousFare;
      for (const row of [...rows.keys()].sort((a, b) => a - b)) {
        const positions = rows.get(row);
        const [first] = positions.values();
        const fare = [...positions.values()].every(seat => seat.fareClass === first.fareClass) ? first.fareClass : '';
        if (fare !== previousFare && fare) {
          const heading = make('h3', 'seat-cabin-class');
          heading.dataset.cabinClass = fare;
          heading.append(make('span', '', first.fareLabel), make('span', '', `${fareCounts.get(fare)} ghế`));
          cabin.append(heading);
        }
        previousFare = fare;
        const exitRow = hasDemoExit && row === 4 && fare === 'ECONOMY';
        if (exitRow) cabin.append(make('p', 'seat-exit-label', 'Cửa thoát hiểm · Hàng 4'));
        const rowElement = make('div', 'seat-plan-row');
        rowElement.dataset.cabinRow = String(row);
        rowElement.classList.toggle('seat-exit-row', exitRow);
        for (const letter of columns) {
          const seat = positions.get(letter);
          rowElement.append(seat ? drawSeat(seat) : make('span', 'seat-plan-label', letter ? '' : String(row)));
        }
        cabin.append(rowElement);
      }
      map.append(cabin);
    }
    if (other.length) drawGroup(rows.size ? 'Vị trí khác' : 'Ghế máy bay', other);
  }

  function drawGroup(label, seats, showBasePrice = false) {
    const section = make('section', '');
    section.append(make('h3', 'seat-group-title', label));
    const grid = make('div', 'seat-group');
    for (const seat of seats) grid.append(drawSeat(seat, seat.number.replace(/^Toa\s+[^-–—]+[-–—]\s*/i, ''), showBasePrice));
    section.append(grid);
    map.append(section);
  }

  function groupCarriages(seats) {
    const carriages = new Map();
    for (const seat of seats) {
      const match = /^toa\s+(.+?)\s*[-–—]\s*(.+)$/i.exec(seat.number.trim());
      const carriage = match ? 'Toa ' + match[1].trim().toUpperCase() : 'Vị trí trên chuyến tàu';
      if (!carriages.has(carriage)) carriages.set(carriage, []);
      carriages.get(carriage).push({ ...seat, label: match ? match[2].trim() : seat.number });
    }
    return [...carriages].sort(([a], [b]) => seatOrder.compare(a, b)).map(([label, positions]) => {
      const [first] = positions;
      const sameFare = positions.every(seat => seat.fareClass === first.fareClass);
      return { label, fareLabel: sameFare ? first.fareLabel : '', fareClass: sameFare ? first.fareClass : '',
        positions: positions.sort((a, b) => seatOrder.compare(a.label, b.label)) };
    });
  }

  function numberedPositions(positions, labelPattern) {
    const indexed = new Map();
    for (const seat of positions) {
      const number = Number(labelPattern.exec(seat.label)?.[1]);
      if (!Number.isSafeInteger(number) || number < 1 || indexed.has(number)) return null;
      indexed.set(number, seat);
    }
    return indexed;
  }

  function drawSeatRows(positions) {
    const indexed = numberedPositions(positions, /^ghế\s+(\d+)$/iu)
      || new Map(positions.map((seat, index) => [index + 1, seat]));
    const starts = new Set([...indexed.keys()].sort((a, b) => a - b).map(number => Math.floor((number - 1) / 4) * 4 + 1));
    const guide = make('div', 'seat-train-row seat-train-guide');
    for (const label of ['A · Cửa sổ', 'B', 'Lối đi', 'C', 'D · Cửa sổ']) {
      guide.append(make('span', 'seat-plan-label', label));
    }
    map.append(guide);
    for (const start of starts) {
      const row = make('div', 'seat-train-row');
      row.dataset.coachRow = String((start + 3) / 4);
      for (const offset of [0, 1, null, 2, 3]) {
        const seat = offset === null ? null : indexed.get(start + offset);
        row.append(seat ? drawSeat(seat, seat.label, true) : make('span', 'seat-plan-label'));
      }
      map.append(row);
    }
  }

  function drawCompartments(carriage, tiers) {
    const slots = new Map();
    const compartments = new Set();
    for (const seat of carriage.positions) {
      const key = `${seat.compartment}:${seat.tier}:${seat.left}`;
      if (!seat.compartment || slots.has(key)) {
        drawGroup('Vị trí giường', carriage.positions, true);
        return;
      }
      slots.set(key, seat);
      compartments.add(seat.compartment);
    }
    const grid = make('div', 'seat-compartments');
    for (const number of [...compartments].sort((a, b) => a - b)) {
      const compartment = make('section', 'seat-compartment');
      compartment.dataset.compartment = String(number);
      compartment.append(make('h4', '', `Khoang ${number}`));
      const guide = make('div', 'seat-berth-row seat-berth-guide');
      for (const label of ['Tầng', 'Dãy trái', 'Dãy phải']) guide.append(make('span', '', label));
      compartment.append(guide);
      for (let tier = tiers; tier >= 1; tier--) {
        const row = make('div', 'seat-berth-row');
        row.dataset.berthTier = String(tier);
        const level = tier === 1 ? 'Dưới' : tier === tiers ? 'Trên' : 'Giữa';
        row.append(make('span', 'seat-plan-label', `T${tier} · ${level}`));
        for (const left of [true, false]) {
          const seat = slots.get(`${number}:${tier}:${left}`);
          row.append(seat ? drawSeat(seat, seat.label, true) : make('span', 'seat-plan-label'));
        }
        compartment.append(row);
      }
      grid.append(compartment);
    }
    map.append(grid);
  }

  function drawTrain(index) {
    activeCarriage = index;
    map.replaceChildren();
    const carriage = trainCarriages[index];
    if (!carriage) return;
    if (!tabs.hidden) {
      map.setAttribute('aria-labelledby', 'seat-carriage-' + index);
      for (const [i, tab] of [...tabs.children].entries()) {
        tab.setAttribute('aria-selected', String(i === index));
        tab.tabIndex = i === index ? 0 : -1;
      }
    }
    const tiers = { SLEEPER_6: 3, SLEEPER_4: 2 }[carriage.fareClass];
    const heading = make('div', 'seat-carriage-heading');
    heading.append(make('h3', '', [carriage.label, carriage.fareLabel].filter(Boolean).join(' · ')),
      make('span', '', `${carriage.positions.length} ${tiers ? 'giường' : 'chỗ'}`));
    map.append(heading);
    map.append(make('p', 'seat-berth-price-note', 'Sơ đồ hiển thị giá cơ bản của từng chỗ.'));
    if (tiers) drawCompartments(carriage, tiers);
    else drawSeatRows(carriage.positions);
    afterDraw();
  }

  function render(isAir, inventory, preferredSeat) {
    trainOverview.hidden = isAir;
    tabs.replaceChildren();
    map.replaceChildren();
    map.removeAttribute('aria-labelledby');
    map.removeAttribute('role');
    if (isAir) {
      tabs.hidden = true;
      drawCabin(inventory);
      afterDraw();
    } else {
      trainCarriages = groupCarriages(inventory);
      tabs.hidden = trainCarriages.length < 2;
      trainOverview.replaceChildren(make('strong', '', 'Đầu tàu'),
        make('span', '', `${trainCarriages.length} toa · ${inventory.length} chỗ`));
      if (!tabs.hidden) {
        map.setAttribute('role', 'tabpanel');
        for (const [index, carriage] of trainCarriages.entries()) {
          const tab = make('button', '');
          tab.append(make('strong', '', carriage.label));
          if (carriage.fareLabel) tab.append(make('small', '', carriage.fareLabel));
          tab.type = 'button';
          tab.id = 'seat-carriage-' + index;
          tab.setAttribute('role', 'tab');
          tab.setAttribute('aria-controls', map.id);
          tab.addEventListener('click', () => drawTrain(index));
          tabs.append(tab);
        }
      }
      const selected = trainCarriages.findIndex(carriage => carriage.positions.some(seat => seat.number === preferredSeat));
      const matchingFare = trainCarriages.findIndex(carriage => carriage.positions.some(seat => seat.inFare && seat.available));
      drawTrain(selected >= 0 ? selected : Math.max(0, matchingFare));
    }
  }

  function showCoachWith(number) {
    const index = trainCarriages.findIndex(carriage => carriage.positions.some(seat => seat.number === number));
    if (index >= 0) drawTrain(index);
  }

  tabs.addEventListener('keydown', event => {
    const last = trainCarriages.length - 1;
    let index = activeCarriage;
    if (event.key === 'ArrowRight') index = index === last ? 0 : index + 1;
    else if (event.key === 'ArrowLeft') index = index === 0 ? last : index - 1;
    else if (event.key === 'Home') index = 0;
    else if (event.key === 'End') index = last;
    else return;
    event.preventDefault();
    drawTrain(index);
    tabs.children[index].focus();
  });

  return {render, showCoachWith};
}
