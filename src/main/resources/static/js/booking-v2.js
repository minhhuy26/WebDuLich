(() => {
  const form = document.querySelector('#checkoutForm');
  if (!form) return;

  const readQuotes = id => JSON.parse(document.getElementById(id).textContent);
  const seatQuotes = readQuotes('bookingSeatQuotes');
  const baseQuotes = readQuotes('bookingBaseQuotes');
  const baggageQuotes = readQuotes('bookingBaggageQuotes');
  const cards = [...form.querySelectorAll('[data-passenger]')];
  const fares = new Map([...form.querySelectorAll('[data-fare]')].map(el => [el.dataset.leg, el.dataset.fare]));
  function cents(value) {
    const amount = String(value ?? 0);
    const [whole, fraction = ''] = amount.replace(/^-/, '').split('.');
    return (amount.startsWith('-') ? -1n : 1n) * (BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0')));
  }
  const inventoryTemplates = [...document.querySelectorAll('[data-seat-inventory]')];
  const automaticLegs = new Set(inventoryTemplates.filter(t => t.dataset.allowAuto === 'true').map(t => t.dataset.seatInventory));
  const allowsAuto = input => automaticLegs.has(input.dataset.leg);
  const inventories = new Map(inventoryTemplates.map(template => [
    template.dataset.seatInventory,
    [...template.content.querySelectorAll('[data-seat]')].map(el => ({
      number: el.dataset.seat,
      id: el.dataset.id,
      fee: cents(el.dataset.fee),
      inFare: el.dataset.inFare === 'true',
      available: el.dataset.free === 'true' && el.dataset.inFare === 'true'
    }))
  ]));
  const isAir = form.dataset.transport === 'AIR';
  const dialog = document.querySelector('#seatDialog');
  const map = dialog.querySelector('[data-seat-map]');
  const tabs = dialog.querySelector('[data-seat-tabs]');
  const autoSeat = dialog.querySelector('[data-auto-seat]');
  const confirmSeat = dialog.querySelector('[data-seat-confirm]');
  const draftSummary = dialog.querySelector('[data-seat-draft]');
  const otherFareLegend = dialog.querySelector('[data-other-fare-legend]');
  const submit = form.querySelector('[type="submit"]');
  const quotedTotal = form.elements.quotedTotal;
  const unavailable = submit.disabled;
  const phone = form.querySelector('#customerPhone');
  const email = form.querySelector('#customerEmail');
  const bookerName = form.querySelector('#customerName');
  const copyBooker = form.querySelector('input[type="checkbox"][name="bookerIsPassenger"]');
  const firstName = cards[0]?.querySelector('.pax-name');
  let manualName = firstName?.value || '';
  let activeField;
  let draftSeat;
  let trainCarriages = [];
  let activeCarriage = 0;
  const currency = new Intl.NumberFormat('vi-VN');
  const seatOrder = new Intl.Collator('vi', { numeric: true, sensitivity: 'base' });
  function money(amount) {
    const absolute = amount < 0n ? -amount : amount;
    const fraction = String(absolute % 100n).padStart(2, '0').replace(/0+$/, '');
    return (amount < 0n ? '-' : '') + currency.format(absolute / 100n) + (fraction ? ',' + fraction : '') + ' đ';
  }
  const seatsOf = input => inventories.get(input.dataset.leg);
  const passengerCard = input => input.closest('[data-passenger]');
  const seatControl = input => input.closest('.checkout-field').querySelector('button');
  form.noValidate = true;

  function normalizeName(value) {
    return value.normalize('NFD').replace(/\p{M}/gu, '').replace(/[đĐ]/g, 'D').toUpperCase().trim().replace(/\s+/g, ' ');
  }

  function setError(input, message, selector = '[data-field-error]') {
    const error = input.closest('.checkout-field').querySelector(selector);
    if (error && error.textContent !== message) error.textContent = message;
    input.setAttribute('aria-invalid', String(Boolean(message)));
  }

  function connectError(input, selector = '[data-field-error]') {
    const field = input.closest('.checkout-field');
    const error = field.querySelector(selector);
    if (!error) return;
    error.id ||= input.id + '-error';
    const description = new Set((input.getAttribute('aria-describedby') || '').split(/\s+/).filter(Boolean));
    const help = field.querySelector('.field-help');
    if (help) {
      help.id ||= input.id + '-help';
      description.add(help.id);
    }
    description.add(error.id);
    input.setAttribute('aria-describedby', [...description].join(' '));
    if (error.textContent.trim()) input.setAttribute('aria-invalid', 'true');
  }

  function ageAtDeparture(birthDate, departure) {
    const [year, month, day] = birthDate.split('-').map(Number);
    const [tripYear, tripMonth, tripDay] = departure.split('-').map(Number);
    return tripYear - year - Number(tripMonth < month || (tripMonth === month && tripDay < day));
  }

  function ageCategory(age) {
    if (age < (isAir ? 2 : 6)) return 'INFANT';
    if (age < (isAir ? 12 : 10)) return 'CHILD';
    return 'ADULT';
  }

  function matchesAge(type, age) {
    if (type === 'SENIOR') return !isAir && age >= 60;
    if (type === 'STUDENT') return !isAir && age >= 10;
    return age >= 0 && type === ageCategory(age);
  }

  function validBirth(value) {
    return value && value <= form.dataset.today && value <= form.dataset.departure;
  }

  function syncPassengerType(card) {
    const value = card.querySelector('.pax-birth').value;
    const select = card.querySelector('.pax-type');
    const age = validBirth(value) ? ageAtDeparture(value, form.dataset.departure) : null;
    for (const option of select.options) {
      option.disabled = age !== null && !matchesAge(option.value, age);
    }
    if (age !== null && !matchesAge(select.value, age)) select.value = ageCategory(age);
  }

  function enhanceBirthDate(native, onEdit) {
    const wrapper = native.closest('.home-date');
    const input = wrapper.querySelector('.pax-birth-text');
    const button = wrapper.querySelector('.date-picker-button');
    input.id = native.id + 'Text';
    input.required = true;
    native.labels[0].htmlFor = input.id;
    native.setAttribute('aria-label', button.getAttribute('aria-label'));
    wrapper.classList.add('enhanced');
    input.hidden = button.hidden = false;
    const display = () => { input.value = native.value.split('-').reverse().join('/'); };
    display();
    input.addEventListener('input', () => {
      const match = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(input.value);
      native.value = match ? [match[3], match[2], match[1]].join('-') : '';
      onEdit(input);
    });
    const calendarChanged = () => { display(); onEdit(input); };
    native.addEventListener('input', calendarChanged);
    native.addEventListener('change', calendarChanged);
    if (typeof native.showPicker === 'function') {
      native.tabIndex = -1;
      button.addEventListener('click', () => native.showPicker());
    } else {
      wrapper.classList.add('native-trigger');
      button.tabIndex = -1;
    }
  }

  const sharing = card => card.querySelector('.pax-type').value === 'INFANT' &&
    (isAir || !card.querySelector('.pax-separate')?.checked);

  function updateParty() {
    for (const card of cards) {
      const infant=card.querySelector('.pax-type').value==='INFANT';
      const companion=card.querySelector('.pax-companion');
      companion.closest('.checkout-field').hidden=!infant;
      companion.required=infant;
      if(!infant) {
        companion.value='';
        setError(companion, '');
      }
      const separate=card.querySelector('.pax-separate');
      if(separate) {
        separate.closest('.checkout-field').hidden=!infant;
        if(!infant) separate.checked=false;
      }
      const baggage=card.querySelector('.pax-baggage');
      if(baggage) { baggage.disabled=sharing(card); if(baggage.disabled) baggage.value='0'; }
      for(const seat of card.querySelectorAll('.pax-seat')) {
        seatControl(seat).disabled=sharing(card);
        if(sharing(card)) { seat.value='SHARED';setError(seatControl(seat),'','[data-seat-error]'); }
        else if(seat.value==='SHARED') seat.value=allowsAuto(seat)?'AUTO':'';
      }
    }
  }

  function validate(input) {
    let message = '';
    const value = input.value.trim();
    if (input === phone && !/^0[0-9]{9}$/.test(value)) {
      message = 'Số điện thoại phải có 10 chữ số và bắt đầu bằng 0.';
    } else if (input === email && (!value || input.validity.typeMismatch)) {
      message = 'Email không hợp lệ.';
    } else if (input.classList.contains('pax-name') && !/^[A-Z]+(?: [A-Z]+)*$/.test(normalizeName(value))) {
      message = 'Họ tên chỉ được chứa chữ cái và khoảng trắng.';
    } else if (input.classList.contains('pax-birth-text')) {
      const birth = passengerCard(input).querySelector('.pax-birth').value;
      const age = ageAtDeparture(birth, form.dataset.departure);
      const type = passengerCard(input).querySelector('.pax-type').value;
      if (!validBirth(birth)) message = 'Nhập ngày sinh hợp lệ theo dd/mm/yyyy, không sau hôm nay hoặc ngày đi.';
      else if (isAir && age < 2 && Date.parse(form.dataset.departure) - Date.parse(birth) < 7 * 86400000)
        message = 'Em bé cần đủ 7 ngày tuổi vào ngày bay.';
      else if (type === 'SENIOR' && age < 60) message = 'Vé người cao tuổi áp dụng từ đủ 60 tuổi.';
      else if (!matchesAge(type, age)) {
        message = 'Tuổi vào ngày khởi hành không khớp đối tượng đã chọn.';
      } else if (form.dataset.return && !matchesAge(type, ageAtDeparture(birth, form.dataset.return))) {
        message = 'Đối tượng hành khách thay đổi ở chiều về. Vui lòng đặt từng chiều riêng.';
      }
    } else if (input.classList.contains('pax-paper')) {
      if (input.required && !/^(?:[0-9]{12}|[A-Z0-9]{8,9})$/i.test(value)) message = 'Nhập CCCD 12 chữ số hoặc hộ chiếu 8–9 ký tự.';
      else if (!input.required && !/^[A-Z0-9]{0,30}$/i.test(value)) message = 'Giấy tờ chỉ được chứa chữ cái và chữ số.';
    } else if(input.classList.contains('pax-companion') && input.required) {
      const adult=cards[Number(value)];
      const birth=adult?.querySelector('.pax-birth').value;
      if(value==='' || adult===passengerCard(input) || !validBirth(birth) || ageAtDeparture(birth,form.dataset.departure)<18)
        message='Chọn hành khách từ đủ 18 tuổi đi kèm.';
    } else if (input.required && !value) {
      message = input.tagName === 'SELECT' ? 'Vui lòng chọn một mục.' : 'Vui lòng nhập thông tin này.';
    }
    setError(input, message);
  }

  function updateDocument(card) {
    const type = card.querySelector('.pax-type').value;
    const birth=card.querySelector('.pax-birth').value;
    const required = type !== 'CHILD' && type !== 'INFANT'
      && (!validBirth(birth) || ageAtDeparture(birth, form.dataset.departure) >= 14);
    const paper = card.querySelector('.pax-paper');
    paper.required = required;
    card.querySelector('[data-doc-label]').textContent = required ? 'Số CCCD / Hộ chiếu' : 'Mã định danh / Giấy khai sinh';
    card.querySelector('[data-doc-star]').hidden = !required;
    paper.placeholder = required ? 'CCCD 12 số hoặc hộ chiếu' : 'Mã định danh / Giấy khai sinh (không bắt buộc)';
    return paper;
  }

  function selectedByOther(input, number) {
    return cards.find(card => card !== passengerCard(input)
      && card.querySelector('.pax-seat[data-leg="' + input.dataset.leg + '"]').value === number);
  }

  function seatLabel(number) {
    if (number === 'SHARED') return 'Đi chung chỗ';
    if (number === 'AUTO') return 'Phân chỗ khi check-in';
    return number || 'Chưa chọn vị trí';
  }

  function pickCaption(input, fee) {
    const button = seatControl(input);
    const caption = seatLabel(input.value);
    button.querySelector('[data-seat-caption]').textContent =
      fee > 0 ? caption + ' · +' + money(fee) : caption;
    const action = button.querySelector('[data-seat-action]');
    action.hidden = input.value === 'SHARED';
    action.textContent = input.value ? 'Đổi ghế' : 'Chọn ghế';
  }

  function updateSummary() {
    const sum = { base: 0n, service: 0n, seat: 0n, baggage: 0n };
    const summarySeats = new Map([...form.querySelectorAll('[data-fare]')].map(leg => {
      const list = leg.querySelector('[data-summary-seats]');
      list.replaceChildren();
      return [leg.dataset.leg, list];
    }));
    let complete = true;
    for (const card of cards) {
      const chosenType = card.querySelector('.pax-type').value;
      const type = !isAir && chosenType==='INFANT' && !sharing(card) ? 'CHILD' : chosenType;
      const baggage = card.querySelector('.pax-baggage')?.value || '0';
      for (const input of card.querySelectorAll('.pax-seat')) {
        const physical = seatsOf(input).find(seat => seat.available && seat.number === input.value);
        const automatic = allowsAuto(input) && input.value === 'AUTO';
        const validSeat = physical && !selectedByOther(input, physical.number);
        const base = baseQuotes[fares.get(input.dataset.leg)]?.[type];
        let quote = validSeat ? seatQuotes[physical.id]?.[type] : base;
        if (isAir && sharing(card)) {
          const companion = cards.find(candidate => candidate.dataset.passenger === card.querySelector('.pax-companion').value);
          const companionInput = companion?.querySelector(`.pax-seat[data-leg="${input.dataset.leg}"]`);
          const companionSeat = seatsOf(input).find(seat => seat.available && seat.number === companionInput?.value);
          if (companionSeat) quote = seatQuotes[companionSeat.id]?.[type];
        }
        pickCaption(input, validSeat ? cents(quote?.seat) : 0n);
        const prefix = cards.length > 1 ? 'HK' + (Number(card.dataset.passenger) + 1) + ' · ' : '';
        summarySeats.get(input.dataset.leg).append(make('li', '', prefix + seatLabel(input.value)));
        complete &&= Boolean((sharing(card) || automatic || validSeat) && quote);
        if (quote) {
          sum.base += cents(quote.base);
          sum.service += cents(quote.service);
          sum.seat += sharing(card)?0n:cents(quote.seat);
        }
        sum.baggage += cents(baggageQuotes[baggage]);
      }
    }
    for (const [key, amount] of Object.entries(sum)) {
      const line = form.querySelector('[data-price="' + key + '"]');
      if (line) line.textContent = money(amount);
    }
    const total = Object.values(sum).reduce((sum, amount) => sum + amount, 0n);
    const requiredSeats=cards.filter(card=>!sharing(card)).length;
    let enoughSeats=requiredSeats>0;
    for(const seats of inventories.values()) enoughSeats &&= seats.filter(seat=>seat.available).length>=requiredSeats;
    complete &&= enoughSeats;
    form.querySelector('[data-total-note]').textContent=enoughSeats?'Chọn đủ vị trí ghế để xác định tổng tiền.':'Chuyến không còn đủ chỗ riêng cho các hành khách đã khai. Vui lòng chọn chuyến khác.';
    quotedTotal.value = complete ? (total / 100n) + '.' + String(total % 100n).padStart(2, '0') : '';
    form.querySelector('#dynamicTotalAmount').textContent =
      complete ? money(total) : '—';
    form.querySelector('[data-total-note]').hidden = complete;
  }

  function make(tag, className, text) {
    const node = document.createElement(tag);
    node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }

  function previewSeat(number) {
    draftSeat = number;
    const seat = seatsOf(activeField).find(item => item.number === number);
    const canConfirm = (allowsAuto(activeField) && number === 'AUTO')
      || (seat?.available && !selectedByOther(activeField, number));
    draftSummary.textContent = canConfirm ? seatLabel(number) + ' · ' + money(seat?.fee ?? 0n) : 'Chưa chọn ghế';
    confirmSeat.disabled = !canConfirm;
    autoSeat.setAttribute('aria-pressed', String(number === 'AUTO'));
    for (const button of map.querySelectorAll('[data-seat]')) {
      button.setAttribute('aria-pressed', String(!button.disabled && button.dataset.seat === number));
    }
  }

  confirmSeat.addEventListener('click', () => {
    if (confirmSeat.disabled) return;
    activeField.value = draftSeat;
    setError(seatControl(activeField), '', '[data-seat-error]');
    updateSummary();
    dialog.close();
  });

  function drawSeat(seat, label = seat.number) {
    const button = make('button', 'seat-option', label);
    button.type = 'button';
    const other = selectedByOther(activeField, seat.number);
    const passenger = other ? Number(other.dataset.passenger) + 1 : null;
    button.disabled = !seat.available || Boolean(other);
    button.dataset.seat = seat.number;
    button.dataset.available = String(!button.disabled);
    if (passenger) button.classList.add('seat-option-party');
    if (!seat.inFare) button.classList.add('seat-option-other-fare');
    const detail = passenger ? 'HK' + passenger : button.disabled ? '—' : seat.fee > 0 ? '+' + money(seat.fee) : '0 đ';
    button.append(make('small', '', detail));
    let description = money(seat.fee);
    if (passenger) description = 'Hành khách ' + passenger + ' đã chọn';
    else if (!seat.inFare) description = 'khác hạng hoặc giá vé đã chọn';
    else if (button.disabled) description = 'không khả dụng';
    button.setAttribute('aria-label', seat.number + ', ' + description);
    button.addEventListener('click', () => previewSeat(seat.number));
    return button;
  }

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
      for (const row of [...rows.keys()].sort((a, b) => a - b)) {
        const rowElement = make('div', 'seat-plan-row');
        for (const letter of columns) {
          const seat = rows.get(row).get(letter);
          rowElement.append(seat ? drawSeat(seat) : make('span', 'seat-plan-label', letter ? '' : String(row)));
        }
        cabin.append(rowElement);
      }
      map.append(cabin);
    }
    if (other.length) drawGroup(rows.size ? 'Vị trí khác' : 'Ghế máy bay', other);
  }

  function drawGroup(label, seats) {
    const section = make('section', '');
    section.append(make('h3', 'seat-group-title', label));
    const grid = make('div', 'seat-group');
    for (const seat of seats) grid.append(drawSeat(seat, seat.number.replace(/^Toa\s+[^-–—]+[-–—]\s*/i, '')));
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
    return [...carriages].sort(([a], [b]) => seatOrder.compare(a, b)).map(([label, positions]) => ({
      label, positions: positions.sort((a, b) => seatOrder.compare(a.label, b.label))
    }));
  }

  function drawTrain(index) {
    activeCarriage = index;
    map.replaceChildren();
    const carriage = trainCarriages[index];
    if (!carriage) return;
    if (tabs.hidden) {
      map.append(make('h3', 'seat-group-title', carriage.label));
    } else {
      map.setAttribute('aria-labelledby', 'seat-carriage-' + index);
      for (const [i, tab] of [...tabs.children].entries()) {
        tab.setAttribute('aria-selected', String(i === index));
        tab.tabIndex = i === index ? 0 : -1;
      }
    }
    const guide = make('div', 'seat-train-row seat-train-guide');
    for (const label of ['Cửa sổ', '', 'Lối đi', '', 'Cửa sổ']) {
      guide.append(make('span', 'seat-plan-label', label));
    }
    map.append(guide);
    for (let start = 0; start < carriage.positions.length; start += 4) {
      const row = make('div', 'seat-train-row');
      for (const offset of [0, 1, null, 2, 3]) {
        const seat = offset === null ? null : carriage.positions[start + offset];
        row.append(seat ? drawSeat(seat, seat.label) : make('span', 'seat-plan-label'));
      }
      map.append(row);
    }
    previewSeat(draftSeat);
  }

  function openSeatMap(card, input) {
    activeField = input;
    draftSeat = input.value;
    dialog.querySelector('[data-seat-context]').textContent =
      'Hành khách ' + (Number(card.dataset.passenger) + 1) + (input.dataset.leg === '0' ? ' · Chiều đi' : ' · Chiều về');
    autoSeat.hidden = !allowsAuto(input);
    otherFareLegend.hidden = !seatsOf(input).some(seat => !seat.inFare);
    tabs.replaceChildren();
    map.replaceChildren();
    map.removeAttribute('aria-labelledby');
    map.removeAttribute('role');
    if (isAir) {
      tabs.hidden = true;
      drawCabin(seatsOf(input));
      previewSeat(draftSeat);
    } else {
      trainCarriages = groupCarriages(seatsOf(input));
      tabs.hidden = trainCarriages.length < 2;
      if (!tabs.hidden) {
        map.setAttribute('role', 'tabpanel');
        for (const [index, carriage] of trainCarriages.entries()) {
          const tab = make('button', '', carriage.label);
          tab.type = 'button';
          tab.id = 'seat-carriage-' + index;
          tab.setAttribute('role', 'tab');
          tab.setAttribute('aria-controls', map.id);
          tab.addEventListener('click', () => drawTrain(index));
          tabs.append(tab);
        }
      }
      const selected = trainCarriages.findIndex(carriage => carriage.positions.some(seat => seat.number === input.value));
      drawTrain(Math.max(0, selected));
    }
    dialog.showModal();
    dialog.querySelector('.seat-dialog-body').scrollTop = 0;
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

  function updatePassenger(card) {
    syncPassengerType(card);
    const paper = updateDocument(card);
    if (paper.value || paper.getAttribute('aria-invalid') === 'true') validate(paper);
    updateParty();
    updateSummary();
  }

  for (const card of cards) {
    const birth = card.querySelector('.pax-birth');
    syncPassengerType(card);
    updateDocument(card);
    enhanceBirthDate(birth, input => {
      updatePassenger(card);
      // Avoid showing an error while the user is still typing an incomplete date.
      if (input.value.length === 10 || input.getAttribute('aria-invalid') === 'true') validate(input);
    });
    card.querySelector('.pax-type').addEventListener('change', () => {
      updatePassenger(card);
      if (birth.value) validate(card.querySelector('.pax-birth-text'));
    });
    card.querySelector('.pax-baggage')?.addEventListener('change', updateSummary);
    card.querySelector('.pax-companion')?.addEventListener('change', updateSummary);
    card.querySelector('.pax-separate')?.addEventListener('change',()=>{updateParty();updateSummary();});
    for (const input of card.querySelectorAll('.pax-seat')) {
      seatControl(input).addEventListener('click', () => openSeatMap(card, input));
    }
  }

  dialog.querySelector('.seat-dialog-close').addEventListener('click', () => dialog.close());
  autoSeat.addEventListener('click', () => previewSeat('AUTO'));
  if (firstName) {
    function syncName() {
      firstName.readOnly = copyBooker.checked;
      if (copyBooker.checked) {
        firstName.value = normalizeName(bookerName.value);
        if (firstName.getAttribute('aria-invalid') === 'true') validate(firstName);
      }
    }
    copyBooker.addEventListener('change', () => {
      if (copyBooker.checked) manualName = firstName.value;
      else firstName.value = manualName;
      syncName();
      setError(firstName, '');
    });
    bookerName.addEventListener('input', syncName);
    syncName();
  }

  const fields = [...form.querySelectorAll('.checkout-field input:not([type="hidden"], .pax-birth), .checkout-field select')];
  for (const field of fields) {
    connectError(field);
    field.addEventListener('blur', () => {
      if (field.classList.contains('pax-name')) field.value = normalizeName(field.value);
      validate(field);
    });
  }
  for (const seat of form.querySelectorAll('.checkout-seat-button')) connectError(seat, '[data-seat-error]');
  const firstInvalid = () => form.querySelector('.checkout-field [aria-invalid="true"]');
  form.addEventListener('submit', event => {
    for (const field of fields) {
      if (field.classList.contains('pax-name')) field.value = normalizeName(field.value);
      validate(field);
    }
    for (const input of form.querySelectorAll('.pax-seat')) {
      const seat = seatsOf(input).find(seat => seat.available && seat.number === input.value);
      const valid = sharing(passengerCard(input)) || (allowsAuto(input) && input.value === 'AUTO') || (seat && !selectedByOther(input, seat.number));
      const button = seatControl(input);
      setError(button, valid ? '' : 'Vui lòng chọn vị trí còn trống.', '[data-seat-error]');
    }
    const firstError = firstInvalid();
    if (firstError) {
      event.preventDefault();
      firstError.focus();
    } else if (!quotedTotal.value) {
      event.preventDefault();
      form.querySelector('[data-total-note]').scrollIntoView({ block: 'nearest' });
    } else if (!unavailable) {
      submit.disabled = true;
    }
  });
  window.addEventListener('pageshow', () => {
    submit.disabled = unavailable;
    updateParty();
    updateSummary();
  });
  updateParty();
  updateSummary();
  const serverErrors = form.querySelector('.checkout-errors');
  if (serverErrors) (firstInvalid() || serverErrors).focus();
})();
