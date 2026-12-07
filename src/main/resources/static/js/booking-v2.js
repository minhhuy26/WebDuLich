import {cents, createSeatPlan, make, markSelected, money, readSeatInventory, seatButton, seatOrder, seatPriceLabel} from './seat-map.js';

(() => {
  const form = document.querySelector('#checkoutForm');
  if (!form) return;

  const backToCatalog = document.querySelector('.checkout-back');
  const readQuotes = id => JSON.parse(document.getElementById(id).textContent);
  const seatQuotes = readQuotes('bookingSeatQuotes');
  const baseQuotes = readQuotes('bookingBaseQuotes');
  const baggageQuotes = readQuotes('bookingBaggageQuotes');
  const cards = [...form.querySelectorAll('[data-passenger]')];
  if (!cards.length) return;
  const passengerPrototype = cards[0].cloneNode(true);
  const maxPassengers = Number(form.dataset.maxPassengers);
  const maxInfants = Number(form.dataset.maxInfants);
  const minimumSoloAge = Number(form.dataset.minimumSoloAge);
  const partySeats = form.querySelector('[data-party-seats]');
  const partyButtons = [...partySeats.querySelectorAll('[data-party-leg]')];
  const addShared = form.querySelector('[data-add-shared]');
  const summaryLegs = [...form.querySelectorAll('[data-fare]')];
  const discountSummary = form.querySelector('[data-discount-summary]');
  const roundTripDiscount = BigInt(form.dataset.roundTripDiscount);
  const groupDiscount = BigInt(form.dataset.groupDiscount);
  const groupMinimumSeats = Number(form.dataset.groupMinimumSeats);
  const travelerPriceTemplate = document.querySelector('#checkoutTravelerPrice').content.firstElementChild;
  const inventoryTemplates = [...document.querySelectorAll('[data-seat-inventory]')];
  const automaticLegs = new Set(inventoryTemplates.filter(t => t.dataset.autoSingle === 'true').map(t => t.dataset.seatInventory));
  const isAutomaticLeg = leg => cards.length === 1 && automaticLegs.has(leg);
  const inventories = new Map(inventoryTemplates.map(template => [
    template.dataset.seatInventory, readSeatInventory(template)
  ]));
  const isAir = form.dataset.transport === 'AIR';
  const infantLabel = isAir ? 'em bé' : 'trẻ nhỏ';
  const dialog = document.querySelector('#seatDialog');
  const map = dialog.querySelector('[data-seat-map]');
  const confirmSeat = dialog.querySelector('[data-seat-confirm]');
  const draftSummary = dialog.querySelector('[data-seat-draft]');
  const partyHelp = dialog.querySelector('[data-seat-party-help]');
  const suggestSeats = dialog.querySelector('[data-suggest-party-seats]');
  const suggestion = dialog.querySelector('[data-seat-suggestion]');
  const pairOptions = dialog.querySelector('[data-checkout-pairs]');
  const pairList = pairOptions.querySelector('[data-checkout-pair-list]');
  const findTrip = pairOptions.querySelector('[data-find-alternative-trip]');
  const nearbyLegend = dialog.querySelector('[data-nearby-legend]');
  const seatWarnings = form.querySelector('[data-seat-warnings]');
  const otherFareLegend = dialog.querySelector('[data-other-fare-legend]');
  const windowLegend = dialog.querySelector('[data-window-legend]');
  const submit = form.querySelector('[data-booking-submit]');
  const quotedTotal = form.elements.quotedTotal;
  const unavailable = submit.disabled;
  const phone = form.querySelector('#customerPhone');
  const email = form.querySelector('#customerEmail');
  const bookerName = form.querySelector('#customerName');
  const copyBooker = form.querySelector('input[type="checkbox"][name="bookerIsPassenger"]');
  let copiedName;
  let manualName;
  let activeField;
  let activeLeg;
  let draftSeat;
  let warningOpener;
  let partyDraft;
  let suggestedAssignment;
  let pairPreview;
  let nearby = new Set();
  const seatPlan = createSeatPlan(dialog, drawSeat, () => {
    if (partyDraft) previewPartySeats();
    else if (pairPreview) previewPair();
    else previewSeat(draftSeat);
  });
  const seatsOf = input => inventories.get(input.dataset.leg);
  const passengerCard = input => input.closest('[data-passenger]');
  const seatControl = input => input.closest('.checkout-field').querySelector('button');
  const seatInput = (card, leg) => card.querySelector(`.pax-seat[data-leg="${leg}"]`);
  const formFields = root => root.querySelectorAll('.checkout-field input:not([type="hidden"], .pax-birth), .checkout-field select');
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
    return age >= 0 && type === ageCategory(age);
  }

  function validBirth(value) {
    return value && value <= form.dataset.today && value <= form.dataset.departure;
  }

  function passengerAge(card) {
    const birth = card.querySelector('.pax-birth').value;
    return validBirth(birth) ? ageAtDeparture(birth, form.dataset.departure) : null;
  }

  function syncPassengerType(card) {
    const select = card.querySelector('.pax-type');
    const age = passengerAge(card);
    const solo = cards.length === 1;
    for (const option of select.options) {
      const childFare = option.value === 'CHILD' || option.value === 'INFANT';
      option.disabled = !option.value || (solo && childFare) || (age !== null && !matchesAge(option.value, age));
    }
    if (!select.value || select.selectedOptions[0]?.disabled) {
      const fallback = age === null ? 'ADULT' : ageCategory(age);
      select.value = [...select.options].some(option => option.value === fallback && !option.disabled) ? fallback : '';
    }
    card.querySelector('[data-solo-age-help]').hidden = !solo;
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

  const isInfant = card => card.querySelector('.pax-type').value === 'INFANT';
  const infantCount = () => cards.filter(isInfant).length;
  const sharing = card => isInfant(card) &&
    (isAir || !card.querySelector('.pax-separate')?.checked);

  function needsCompanion(card) {
    const age = passengerAge(card);
    return cards.length > 1 && (age === null ? ['INFANT', 'CHILD'].includes(card.querySelector('.pax-type').value)
      : age < minimumSoloAge);
  }

  function companionChoice(card) {
    const value = card.querySelector('.pax-companion').value;
    return value === '' ? null : cards[Number(value)];
  }

  function selectedCompanion(card) {
    const adult = companionChoice(card);
    return adult && adult !== card && passengerAge(adult) >= 18 ? adult : null;
  }

  function companionLabel(card) {
    return `${summaryName(card)} · ${passengerAge(card)} tuổi`;
  }

  function updateCompanions(previousChoices) {
    const adults = cards.filter(card => passengerAge(card) >= 18);
    for (const [index, card] of cards.entries()) {
      const select = card.querySelector('.pax-companion');
      const required = needsCompanion(card);
      const previous = previousChoices ? previousChoices[index] : companionChoice(card);
      const candidates = required ? adults.filter(adult => adult !== card) : [];
      select.closest('.checkout-field').hidden = !required;
      select.required = required;
      select.disabled = !required;
      card.querySelector('[data-companion-help]').hidden = !required || candidates.length > 0;
      select.replaceChildren(new Option('Chọn người đi kèm từ đủ 18 tuổi', ''),
        ...candidates.map(adult => new Option(companionLabel(adult), adult.dataset.passenger)));
      select.value = candidates.includes(previous) ? previous.dataset.passenger : '';
      if (!required) setError(select, '');
      else if (previous || select.getAttribute('aria-invalid') === 'true') validate(select);
    }
  }

  function updateParty(previousChoices) {
    for (const card of cards) {
      syncPassengerType(card);
      updateDocument(card);
      const infant = isInfant(card);
      const separate=card.querySelector('.pax-separate');
      if(separate) {
        separate.closest('.checkout-field').hidden=!infant;
        if(!infant) separate.checked=false;
      }
      const baggage=card.querySelector('.pax-baggage');
      if(baggage) { baggage.disabled=sharing(card); if(baggage.disabled) baggage.value='0'; }
      const shared = sharing(card);
      card.querySelector('[data-remove-shared]').hidden = !infant || cards.length === 1;
      for (const seat of card.querySelectorAll('.pax-seat')) {
        const button = seatControl(seat);
        const automatic = isAutomaticLeg(seat.dataset.leg);
        button.disabled = shared || automatic;
        if (button.disabled) {
          seat.value = shared ? 'SHARED' : 'AUTO';
          setError(button, '', '[data-seat-error]');
        } else if (seat.value === 'SHARED' || seat.value === 'AUTO') seat.value = '';
      }
    }
    updateCompanions(previousChoices);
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
      else if (cards.length === 1 && age < minimumSoloAge) message = form.dataset.soloAgeMessage;
      else if (isAir && age < 2 && Date.parse(form.dataset.departure) - Date.parse(birth) < 7 * 86400000)
        message = 'Em bé cần đủ 7 ngày tuổi vào ngày bay.';
      else if (!matchesAge(type, age)) {
        message = 'Tuổi vào ngày khởi hành không khớp đối tượng đã chọn.';
      } else if (form.dataset.return && !matchesAge(type, ageAtDeparture(birth, form.dataset.return))) {
        message = 'Đối tượng hành khách thay đổi ở chiều về. Vui lòng đặt từng chiều riêng.';
      }
    } else if (input.classList.contains('pax-paper')) {
      if (input.required && !/^(?:[0-9]{12}|[A-Z0-9]{8,9})$/i.test(value)) message = 'Nhập CCCD 12 chữ số hoặc hộ chiếu 8–9 ký tự.';
      else if (!input.required && !/^[A-Z0-9]{0,30}$/i.test(value)) message = 'Giấy tờ chỉ được chứa chữ cái và chữ số.';
    } else if (input.classList.contains('pax-companion') && input.required) {
      if (!selectedCompanion(passengerCard(input))) message = 'Chọn người đi kèm từ đủ 18 tuổi trong cùng đơn.';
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
  }

  function selectedByOther(input, number) {
    return cards.find(card => card !== passengerCard(input)
      && seatInput(card, input.dataset.leg).value === number);
  }

  function selectedSeat(input) {
    const seat = seatsOf(input).find(seat => seat.available && seat.number === input.value);
    return seat && !selectedByOther(input, seat.number) ? seat : null;
  }

  function nextTo(first, second) {
    return Boolean(first?.section && first.section === second?.section && first.number !== second.number
      && Math.abs(first.index - second.index) <= 1);
  }

  function companionGroups() {
    const groups = new Map();
    for (const child of cards.filter(card => needsCompanion(card) && !sharing(card))) {
      const adult = selectedCompanion(child);
      if (!adult) continue;
      if (!groups.has(adult)) groups.set(adult, []);
      groups.get(adult).push(child);
    }
    return groups;
  }

  function updateSeatWarnings() {
    const list = seatWarnings.querySelector('ul');
    const previous = new Map([...list.children].map(row => [row.dataset.warningKey, row]));
    const warnings = [];
    const groups = companionGroups();
    for (const {dataset: {leg}} of summaryLegs) {
      for (const [adult, children] of groups) {
        const adultSeat = selectedSeat(seatInput(adult, leg));
        if (!adultSeat) continue;
        for (const child of children) {
          const childSeat = selectedSeat(seatInput(child, leg));
          if (!childSeat || nextTo(childSeat, adultSeat)) continue;
          const pair = `${summaryName(child)} (${childSeat.number}) và ${summaryName(adult)} (${adultSeat.number})`;
          const message = childSeat.section && adultSeat.section ? `${pair} có chỗ không liền nhau.`
            : `Chưa xác định được chỗ liền nhau của ${pair} theo sơ đồ.`;
          const direction = leg === '0' ? 'Chiều đi' : 'Chiều về';
          const key = `${leg}:${child.dataset.passenger}`;
          let row = previous.get(key);
          if (!row) {
            row = make('li', 'seat-warning-row');
            row.dataset.warningKey = key;
            const button = make('button', 'seat-warning-action', 'Đổi ghế');
            button.type = 'button';
            button.dataset.changeWarningSeat = '';
            button.setAttribute('aria-haspopup', 'dialog');
            button.addEventListener('click', () => {
              warningOpener = button;
              openPassengerSeat(seatInput(cards[Number(row.dataset.warningPassenger)], leg), true);
            });
            const copy = make('span', '');
            copy.dataset.warningMessage = '';
            row.append(copy, button);
          }
          row.dataset.warningPassenger = child.dataset.passenger;
          const text = `${direction} · ${message}`;
          if (row.firstElementChild.textContent !== text) row.firstElementChild.textContent = text;
          row.lastElementChild.setAttribute('aria-label', `Đổi ghế ${direction.toLowerCase()} cho ${summaryName(child)}`);
          warnings.push(row);
          previous.delete(key);
        }
      }
    }
    for (const row of previous.values()) row.remove();
    for (const [index, row] of warnings.entries()) {
      if (list.children[index] !== row) list.insertBefore(row, list.children[index] ?? null);
    }
    seatWarnings.hidden = warnings.length === 0;
  }

  function seatLabel(number) {
    if (number === 'SHARED') return 'Đi chung chỗ';
    if (number === 'AUTO') return 'Phân ghế ngẫu nhiên';
    return number || 'Chưa chọn vị trí';
  }

  function pickCaption(input, fee) {
    const button = seatControl(input);
    const caption = seatLabel(input.value);
    button.querySelector('[data-seat-caption]').textContent =
      fee > 0 ? caption + ' · +' + money(fee) : caption;
    const action = button.querySelector('[data-seat-action]');
    action.hidden = button.disabled;
    action.textContent = input.value ? 'Đổi ghế' : 'Chọn ghế';
  }

  function passengerPrice(card, leg, fare, discountRate) {
    const input = seatInput(card, leg);
    const shared = sharing(card);
    const chosenType = card.querySelector('.pax-type').value;
    const type = !isAir && chosenType === 'INFANT' && !shared ? 'CHILD' : chosenType;
    const baggage = shared ? '0' : card.querySelector('.pax-baggage')?.value || '0';
    const physical = selectedSeat(input);
    const automatic = isAutomaticLeg(leg) && input.value === 'AUTO';
    const companion = selectedCompanion(card);
    const companionSeat = shared && companion ? selectedSeat(seatInput(companion, leg)) : null;
    let quote = physical ? seatQuotes[physical.id]?.[type] : baseQuotes[fare]?.[type];
    if (isAir && shared) {
      quote = companionSeat ? seatQuotes[companionSeat.id]?.[type] : null;
    }
    const priced = Boolean(quote && (shared || automatic || physical));
    const ready = priced && (!needsCompanion(card) || companion !== null);
    const base = quote ? cents(quote.base) : null;
    const prices = {
      base,
      discount: base === null ? null : -((base * discountRate + 50n) / 100n),
      service: quote ? cents(quote.service) : null,
      seat: priced ? (shared ? 0n : cents(quote.seat)) : null,
      baggage: cents(baggageQuotes[baggage])
    };
    pickCaption(input, physical ? prices.seat ?? 0n : 0n);
    const seat = companionSeat ? `Ngồi chung chỗ ${companionSeat.number}` : seatLabel(input.value);
    return {prices, baggage, ready, companion, seat};
  }

  function summaryName(card) {
    const name = card.querySelector('.pax-name').value.trim();
    return name || `Hành khách ${Number(card.dataset.passenger) + 1}`;
  }

  function refreshSummaryName(card) {
    for (const row of form.querySelectorAll(`[data-summary-traveler="${card.dataset.passenger}"]`)) {
      row.querySelector('[data-summary-name]').textContent = summaryName(card);
    }
    const index = card.dataset.passenger;
    for (const option of form.querySelectorAll(`.pax-companion option[value="${index}"]`)) {
      option.textContent = companionLabel(card);
    }
    for (const line of form.querySelectorAll(`[data-summary-companion="${index}"]`)) {
      line.textContent = `Đi cùng ${summaryName(card)}`;
    }
    updateSeatWarnings();
  }

  function summaryPriceRow(card, line, total) {
    const row = travelerPriceTemplate.cloneNode(true);
    row.dataset.summaryTraveler = card.dataset.passenger;
    row.querySelector('[data-summary-name]').textContent = summaryName(card);
    row.querySelector('[data-summary-seat]').textContent = line.seat;
    if (line.companion) {
      const companion = row.querySelector('[data-summary-companion]');
      companion.dataset.summaryCompanion = line.companion.dataset.passenger;
      companion.textContent = `Đi cùng ${summaryName(line.companion)}`;
      companion.hidden = false;
    }
    const amount = row.querySelector('[data-summary-passenger-total]');
    amount.textContent = line.ready ? money(total) : '—';
    amount.setAttribute('aria-label', line.ready ? `Thành tiền ${amount.textContent}` : 'Chưa xác định thành tiền');
    for (const [key, value] of Object.entries(line.prices)) {
      const field = row.querySelector(`[data-summary-price="${key}"]`);
      if (field) field.textContent = value === null ? '—' : money(value);
    }
    row.querySelector('[data-summary-price="discount"]').parentElement.hidden =
      line.prices.discount === null || line.prices.discount === 0n;
    if (line.baggage !== '0') {
      row.querySelector('[data-summary-baggage-label]').textContent = `Hành lý mua thêm (${line.baggage} kg)`;
    }
    return row;
  }

  function updateSummary() {
    const group = {base: 0n, discount: 0n, service: 0n, seat: 0n, baggage: 0n};
    const requiredSeats = cards.filter(card => !sharing(card)).length;
    const qualifiesForGroup = requiredSeats >= groupMinimumSeats;
    const discountRate = qualifiesForGroup ? groupDiscount : summaryLegs.length === 2 ? roundTripDiscount : 0n;
    const infants = infantCount();
    const otherPassengers = cards.length - infants;
    const validPartySize = otherPassengers >= 1 && otherPassengers <= maxPassengers && infants <= maxInfants;
    let enoughSeats = true;
    let complete = validPartySize;
    let groupTotal = 0n;
    for (const section of summaryLegs) {
      const {leg, fare} = section.dataset;
      const hasSeats = requiredSeats > 0 && inventories.get(leg).filter(seat => seat.available).length >= requiredSeats;
      let legReady = hasSeats;
      let legTotal = 0n;
      const rows = cards.map(card => {
        const line = passengerPrice(card, leg, fare, discountRate);
        let total = 0n;
        for (const [key, value] of Object.entries(line.prices)) {
          group[key] += value ?? 0n;
          total += value ?? 0n;
        }
        legReady &&= line.ready;
        legTotal += total;
        return summaryPriceRow(card, line, total);
      });
      section.querySelector('[data-summary-travelers]').replaceChildren(...rows);
      const subtotal = form.querySelector(`[data-summary-leg-total="${leg}"]`);
      if (subtotal) subtotal.textContent = legReady ? money(legTotal) : '—';
      groupTotal += legTotal;
      complete &&= legReady;
      enoughSeats &&= hasSeats;
    }
    for (const [key, value] of Object.entries(group)) {
      const field = form.querySelector(`[data-price="${key}"]`);
      if (field) field.textContent = complete ? money(value) : '—';
    }
    discountSummary.hidden = discountRate === 0n || (complete && group.discount === 0n);
    discountSummary.querySelector('[data-discount-label]').textContent =
      `Ưu đãi ${qualifiesForGroup ? 'nhóm' : 'khứ hồi'} (${discountRate}%)`;
    const note = form.querySelector('[data-total-note]');
    if (!validPartySize) {
      note.textContent = `Mỗi đơn cần từ 1 đến ${maxPassengers} người lớn hoặc trẻ em và tối đa ${maxInfants} ${infantLabel}.`;
    } else if (!enoughSeats) {
      note.textContent = 'Chuyến không còn đủ chỗ riêng cho các hành khách đã khai. Vui lòng chọn chuyến khác.';
    } else {
      note.textContent = cards.some(needsCompanion)
        ? 'Hoàn tất chọn chỗ và người đi kèm để xác định tổng tiền.' : 'Chọn đủ vị trí ghế để xác định tổng tiền.';
    }
    quotedTotal.value = complete ? (groupTotal / 100n) + '.' + String(groupTotal % 100n).padStart(2, '0') : '';
    form.querySelector('#dynamicTotalAmount').textContent = complete ? money(groupTotal) : '—';
    form.querySelector('[data-group-total-label]').textContent = cards.length > 1 ? 'Tổng thanh toán cả nhóm' : 'Tổng thanh toán';
    note.hidden = complete;
    form.querySelector('[data-party-price-label]').textContent = `Giá vé cơ bản (×${cards.length} khách)`;
    updateSeatWarnings();
    updatePartySeats();
  }

  function updatePartySeats() {
    const shared = cards.filter(sharing).length;
    const infants = infantCount();
    for (const button of partyButtons) {
      const leg = button.dataset.partyLeg;
      const numbers = cards.filter(card => !sharing(card)).map(card => seatInput(card, leg).value);
      const automatic = isAutomaticLeg(leg);
      const selected = numbers.filter(Boolean).map(seatLabel);
      button.querySelector('[data-party-seat-caption]').textContent = selected.join(', ') || 'Chưa chọn ghế';
      button.querySelector('[data-party-seat-action]').textContent = automatic
        ? (leg === '0' ? 'Đặt cho nhóm' : 'Tự phân ghế') : (cards.length === 1 ? 'Chọn ghế' : 'Chọn nhiều ghế');
      button.disabled = unavailable || (leg === '0' ? partySeatLimit(leg) < partySeatMinimum(leg)
        : automatic || numbers.length === 0);
    }
    if (isAir) {
      form.querySelector('#party-seat-help').textContent = cards.length === 1 && automaticLegs.size
        ? 'Một khách Phổ thông được phân ghế ngẫu nhiên. Đặt cho nhóm để chọn ghế.'
        : 'Mọi hành khách đi cùng hạng vé đã chọn trên từng chặng.';
    }
    partySeats.querySelector('[data-party-count]').textContent =
      `${cards.length - infants}/${maxPassengers} người lớn và trẻ em · ${infants}/${maxInfants} ${infantLabel} · ${cards.length - shared} chỗ riêng`;
    addShared.disabled = unavailable || infants >= maxInfants || infants === cards.length;
    const catalogUrl = new URL(backToCatalog.href);
    catalogUrl.searchParams.set('passengers', Math.min(maxPassengers, Math.max(1, cards.length - infants)));
    backToCatalog.href = catalogUrl.href;
  }

  function previewSeat(number) {
    pairPreview = null;
    draftSeat = number;
    const seat = seatsOf(activeField).find(item => item.number === number);
    const canConfirm = seat?.available && !selectedByOther(activeField, number);
    draftSummary.textContent = canConfirm ? seatLabel(number) + ' · ' + seatPriceLabel(seat, !isAir) : 'Chưa chọn ghế';
    confirmSeat.disabled = !canConfirm;
    confirmSeat.textContent = 'Xác nhận';
    pairList.querySelector('[aria-pressed="true"]')?.setAttribute('aria-pressed', 'false');
    markSelected(map, new Set([number]));
  }

  function previewPair() {
    const {childSeat, adultSeat, adultInput} = pairPreview;
    draftSummary.textContent = `${summaryName(passengerCard(activeField))} · ${childSeat.number} / ${summaryName(passengerCard(adultInput))} · ${adultSeat.number}`;
    confirmSeat.textContent = 'Xác nhận đổi cả hai';
    confirmSeat.disabled = false;
    markSelected(map, new Set([childSeat.number, adultSeat.number]));
  }

  function renderPairChoices(card, inventory) {
    pairOptions.hidden = true;
    pairList.replaceChildren();
    if (!card || nearby.size || !needsCompanion(card) || !selectedSeat(activeField)) return;
    const adult = selectedCompanion(card);
    if (!adult) return;
    const adultInput = seatInput(adult, activeLeg);
    if (!selectedSeat(adultInput)) return;
    const taken = new Set(cards.map(person => seatInput(person, activeLeg).value));
    const open = inventory.filter(seat => seat.available && !taken.has(seat.number));
    const pairs = [];
    for (const [index, childSeat] of open.entries()) {
      for (const adultSeat of open.slice(index + 1)) {
        if (nextTo(childSeat, adultSeat)) pairs.push({childSeat, adultSeat, adultInput});
      }
    }
    const cost = ({childSeat, adultSeat}) => childSeat.basePrice + childSeat.fee + adultSeat.basePrice + adultSeat.fee;
    pairs.sort((a, b) => cost(a) === cost(b) ? 0 : cost(a) < cost(b) ? -1 : 1);
    for (const pair of pairs.slice(0, 5)) {
      const button = make('button', 'seat-pair-option');
      button.type = 'button';
      button.dataset.seatPair = '';
      button.setAttribute('aria-pressed', 'false');
      button.append(make('strong', '', `${summaryName(card)} · ${pair.childSeat.number}`),
        make('span', '', `${summaryName(adult)} · ${pair.adultSeat.number}`));
      button.addEventListener('click', () => {
        pairList.querySelector('[aria-pressed="true"]')?.setAttribute('aria-pressed', 'false');
        button.setAttribute('aria-pressed', 'true');
        pairPreview = pair;
        seatPlan.showCoachWith(pair.childSeat.number);
        previewPair();
      });
      pairList.append(button);
    }
    pairOptions.querySelector('[data-checkout-no-pair]').hidden = pairs.length > 0;
    findTrip.hidden = pairs.length > 0;
    pairOptions.hidden = false;
  }

  function partySeatLimit(leg = activeLeg) {
    const shared = cards.filter(sharing).length;
    if (leg === '1') return cards.length - shared;
    const seatedInfants = infantCount() - shared;
    const outboundSeats = inventories.get('0').filter(seat => seat.available).length;
    const returnSeats = inventories.get('1')?.filter(seat => seat.available).length ?? outboundSeats;
    return Math.min(maxPassengers + seatedInfants, outboundSeats, returnSeats);
  }

  function partySeatMinimum(leg) {
    return leg === '0' && isAutomaticLeg(leg) ? 2 : 1;
  }

  function previewPartySeats() {
    const count = partyDraft.size;
    const limit = partySeatLimit();
    const minimum = partySeatMinimum(activeLeg);
    const returning = activeLeg === '1';
    partyHelp.textContent = returning
      ? `Chọn đúng ${limit} ghế chiều về cho các hành khách có chỗ riêng.`
      : `Chọn ${minimum === limit ? limit : `từ ${minimum} đến ${limit}`} ghế. ${minimum === 2
        ? 'Mỗi ghế tạo một mục hành khách.'
        : 'Nếu giảm số ghế, thông tin của khách bị bỏ ghế sẽ được xóa khỏi đơn.'}`;
    const switchesToAuto = !returning && count === 1 && minimum === 1 && automaticLegs.has(activeLeg) && !cards.some(sharing);
    draftSummary.textContent = count ? `${count}/${limit} ghế · ${[...partyDraft].join(', ')}` : 'Chưa chọn ghế';
    if (switchesToAuto) draftSummary.textContent = '1 khách · Phân ghế ngẫu nhiên';
    confirmSeat.disabled = count < minimum || count > limit || (returning && count !== limit);
    markSelected(map, partyDraft);
  }

  function togglePartySeat(number) {
    if (partyDraft.has(number)) partyDraft.delete(number);
    else if (partyDraft.size < partySeatLimit()) partyDraft.add(number);
    else return;
    suggestedAssignment = null;
    suggestion.hidden = true;
    previewPartySeats();
  }

  function partyAssignment(numbers) {
    const remaining = new Set(numbers);
    const assigned = new Map();
    const seated = cards.filter(card => !sharing(card));
    for (const card of seated) {
      const number = seatInput(card, activeLeg).value;
      if (remaining.delete(number)) assigned.set(card, number);
    }
    const newNumbers = [...remaining];
    for (const card of seated) {
      if (!assigned.has(card) && newNumbers.length) assigned.set(card, newNumbers.shift());
    }
    return assigned;
  }

  function applyPartySeats() {
    const assigned = suggestedAssignment ?? partyAssignment(partyDraft);
    const assignedNumbers = new Set(assigned.values());
    const additions = [...partyDraft].filter(number => !assignedNumbers.has(number)).map(number => {
      const card = newPassenger('ADULT');
      assigned.set(card, number);
      return card;
    });
    for (const [card, number] of assigned) {
      const input = seatInput(card, activeLeg);
      input.value = number;
      setError(seatControl(input), '', '[data-seat-error]');
    }
    if (activeLeg === '0') {
      replacePassengers([...cards.filter(card => sharing(card) || assigned.has(card)), ...additions]);
    }
  }

  suggestSeats.addEventListener('click', () => {
    const seated = cards.filter(card => !sharing(card));
    const available = inventories.get(activeLeg).filter(seat => seat.available).sort((a, b) => {
      const difference = a.basePrice + a.fee - b.basePrice - b.fee;
      return difference === 0n ? seatOrder.compare(a.number, b.number) : difference < 0n ? -1 : 1;
    });
    if (available.length < seated.length) return;
    const assigned = new Map();
    const reserved = new Set();
    const preferred = partyAssignment(partyDraft);
    const assign = (card, seat) => {
      assigned.set(card, seat.number);
      reserved.add(seat.number);
    };
    const groups = [...companionGroups()].sort((a, b) => b[1].length - a[1].length);
    for (const [adult, children] of groups) {
      const open = available.filter(seat => !reserved.has(seat.number));
      const options = open.map(seat => {
        const neighbors = open.filter(other => nextTo(seat, other));
        return {seat, neighbors, paired: Math.min(children.length, neighbors.length)};
      });
      options.sort((a, b) => b.paired - a.paired
        || Number(b.seat.number === preferred.get(adult)) - Number(a.seat.number === preferred.get(adult)));
      const best = options[0];
      if (!best?.paired) continue;
      assign(adult, best.seat);
      for (const child of children) {
        const free = best.neighbors.filter(seat => !reserved.has(seat.number));
        const seat = free.find(seat => seat.number === preferred.get(child)) ?? free[0];
        if (seat) assign(child, seat);
      }
    }
    suggestion.hidden = false;
    if (!assigned.size) {
      suggestion.textContent = 'Không tìm được cặp chỗ liền nhau còn trống trên sơ đồ chiều này.';
      return;
    }
    for (const card of seated) {
      if (assigned.has(card)) continue;
      const free = available.filter(seat => !reserved.has(seat.number));
      assign(card, free.find(seat => seat.number === preferred.get(card)) ?? free[0]);
    }
    suggestedAssignment = assigned;
    partyDraft = new Set(assigned.values());
    suggestion.textContent = seated.map(card => `${summaryName(card)} · ${assigned.get(card)}`).join(' / ');
    if (isAir) previewPartySeats();
    else seatPlan.showCoachWith([...partyDraft][0]);
  });

  confirmSeat.addEventListener('click', () => {
    if (confirmSeat.disabled) return;
    if (partyDraft) applyPartySeats();
    else if (pairPreview) {
      const {childSeat, adultSeat, adultInput} = pairPreview;
      activeField.value = childSeat.number;
      adultInput.value = adultSeat.number;
      setError(seatControl(activeField), '', '[data-seat-error]');
      setError(seatControl(adultInput), '', '[data-seat-error]');
    }
    else {
      activeField.value = draftSeat;
      setError(seatControl(activeField), '', '[data-seat-error]');
    }
    updateSummary();
    dialog.close();
  });

  function drawSeat(seat, label = seat.number, showBasePrice = false) {
    return seatButton(seat, label, showBasePrice, {
      other: partyDraft ? null : selectedByOther(activeField, seat.number),
      nearby: nearby.has(seat.number),
      choose: partyDraft ? togglePartySeat : previewSeat
    });
  }

  function showSeatMap(context, initialSeat, preferNearby = false) {
    pairPreview = null;
    const inventory = inventories.get(activeLeg);
    const groups = companionGroups();
    const card = partyDraft ? null : passengerCard(activeField);
    const relatives = card ? (groups.get(card) ?? [...groups].filter(([, children]) => children.includes(card)).map(([adult]) => adult)) : [];
    const anchors = relatives.map(person => selectedSeat(seatInput(person, activeLeg))).filter(Boolean);
    nearby = new Set(inventory.filter(seat => seat.available && anchors.some(anchor => nextTo(seat, anchor))
      && !selectedByOther(activeField, seat.number)).map(seat => seat.number));
    nearbyLegend.hidden = nearby.size === 0;
    renderPairChoices(card, inventory);
    suggestSeats.hidden = !partyDraft || groups.size === 0 || inventory.filter(seat => seat.available).length < cards.filter(person => !sharing(person)).length;
    suggestion.hidden = true;
    dialog.querySelector('[data-seat-context]').textContent = context;
    partyHelp.hidden = !partyDraft;
    confirmSeat.textContent = partyDraft ? 'Xác nhận ghế' : 'Xác nhận';
    otherFareLegend.hidden = !inventory.some(seat => !seat.inFare);
    windowLegend.hidden = !inventory.some(seat => seat.window && seat.inFare);
    const nearbySeat = [...nearby][0];
    const preferredSeat = preferNearby ? nearbySeat || initialSeat : initialSeat || nearbySeat;
    seatPlan.render(isAir, inventory, preferredSeat);
    dialog.showModal();
    dialog.querySelector('.seat-dialog-body').scrollTop = 0;
  }

  function openPassengerSeat(input, preferNearby = false) {
    partyDraft = null;
    activeField = input;
    activeLeg = input.dataset.leg;
    draftSeat = input.value;
    const direction = activeLeg === '0' ? 'Chiều đi' : 'Chiều về';
    showSeatMap(`${summaryName(passengerCard(input))} · ${direction}`, draftSeat, preferNearby);
  }

  function updatePassenger(card) {
    updateParty();
    const paper = card.querySelector('.pax-paper');
    if (paper.value || paper.getAttribute('aria-invalid') === 'true') validate(paper);
    updateSummary();
  }

  function newPassenger(type) {
    const card = passengerPrototype.cloneNode(true);
    for (const input of card.querySelectorAll('input')) {
      if (input.name.startsWith('_')) continue;
      if (input.type === 'checkbox') input.checked = false;
      else input.value = '';
    }
    for (const select of card.querySelectorAll('select')) select.selectedIndex = 0;
    for (const error of card.querySelectorAll('[data-field-error], [data-seat-error]')) error.textContent = '';
    for (const field of card.querySelectorAll('[aria-invalid]')) field.removeAttribute('aria-invalid');
    card.querySelector('.pax-type').value = type;
    return card;
  }

  function reindexPassenger(card, index) {
    card.dataset.passenger = String(index);
    card.querySelector('h3').textContent = `Hành khách ${index + 1}`;
    const attributes = ['id', 'for', 'name', 'aria-describedby', 'aria-label'];
    for (const element of card.querySelectorAll(attributes.map(name => `[${name}]`).join(','))) {
      for (const attribute of attributes) {
        const value = element.getAttribute(attribute);
        if (!value) continue;
        element.setAttribute(attribute, value
          .replace(/passengers\[\d+\]/g, `passengers[${index}]`)
          .replace(/passengers\d+\b/g, `passengers${index}`)
          .replace(/choose-seat-\d+-/g, `choose-seat-${index}-`)
          .replace(/hành khách \d+/gi, label => label.replace(/\d+$/, String(index + 1))));
      }
    }
  }

  function replacePassengers(next) {
    const previous = [...cards];
    const companions = next.map(companionChoice);
    for (const card of previous) if (!next.includes(card)) card.remove();
    cards.splice(0, cards.length, ...next);
    for (const [index, card] of cards.entries()) {
      reindexPassenger(card, index);
      if (!previous.includes(card)) {
        addShared.before(card);
        initializePassenger(card);
      }
    }
    syncBooker();
    updateParty(companions);
    for (const card of cards) {
      const birth = card.querySelector('.pax-birth-text');
      if (birth.value) validate(birth);
    }
  }

  function initializeFields(root) {
    for (const field of formFields(root)) {
      connectError(field);
      field.addEventListener('blur', () => {
        if (field.classList.contains('pax-name')) {
          field.value = normalizeName(field.value);
          refreshSummaryName(passengerCard(field));
        }
        if (field.value.trim() || field.getAttribute('aria-invalid') === 'true') validate(field);
      });
    }
  }

  function initializePassenger(card) {
    card.querySelector('.pax-name').addEventListener('input', () => refreshSummaryName(card));
    const birth = card.querySelector('.pax-birth');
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
    const companion = card.querySelector('.pax-companion');
    companion.addEventListener('change', () => {
      validate(companion);
      updateSummary();
    });
    card.querySelector('.pax-separate')?.addEventListener('change',()=>{updateParty();updateSummary();});
    for (const input of card.querySelectorAll('.pax-seat')) {
      const button = seatControl(input);
      connectError(button, '[data-seat-error]');
      button.addEventListener('click', () => openPassengerSeat(input));
    }
    card.querySelector('[data-remove-shared]').addEventListener('click', () => {
      replacePassengers(cards.filter(other => other !== card));
      updateSummary();
      addShared.focus();
    });
    initializeFields(card);
  }

  dialog.querySelector('.seat-dialog-close').addEventListener('click', () => dialog.close());
  findTrip.addEventListener('click', () => {
    form.elements.tripLeg.value = activeLeg;
    form.elements.tripPassenger.value = passengerCard(activeField).dataset.passenger;
  });
  dialog.addEventListener('close', () => {
    if (!warningOpener) return;
    (warningOpener.isConnected ? warningOpener : submit).focus();
    warningOpener = null;
  });
  function syncBooker() {
    const firstName = copyBooker.checked ? cards[0].querySelector('.pax-name') : null;
    if (copiedName !== firstName) {
      if (copiedName) {
        copiedName.readOnly = false;
        copiedName.value = manualName;
        setError(copiedName, '');
      }
      copiedName = firstName;
      if (copiedName) {
        manualName = copiedName.value;
        copiedName.readOnly = true;
      }
    }
    if (copiedName) {
      copiedName.value = normalizeName(bookerName.value);
      if (copiedName.getAttribute('aria-invalid') === 'true') validate(copiedName);
    }
    cards.forEach(refreshSummaryName);
  }

  for (const button of partyButtons) {
    button.addEventListener('click', () => {
      activeLeg = button.dataset.partyLeg;
      const available = new Set(inventories.get(activeLeg).filter(seat => seat.available).map(seat => seat.number));
      partyDraft = new Set(cards.map(card => seatInput(card, activeLeg).value).filter(number => available.has(number)));
      suggestedAssignment = null;
      const leg = activeLeg === '0' ? 'Chiều đi' : 'Chiều về';
      showSeatMap(`Ghế cho nhóm đi cùng · ${leg}`, [...partyDraft][0]);
    });
  }
  addShared.addEventListener('click', () => {
    const card = newPassenger('INFANT');
    replacePassengers([...cards, card]);
    updateSummary();
    card.querySelector('.pax-name').focus();
  });
  for (const card of cards) initializePassenger(card);
  initializeFields(form.querySelector('[aria-labelledby="contact-heading"]'));
  copyBooker.addEventListener('change', syncBooker);
  bookerName.addEventListener('input', syncBooker);
  syncBooker();
  partySeats.hidden = addShared.hidden = false;
  const firstInvalid = () => form.querySelector('.checkout-field [aria-invalid="true"]');
  form.addEventListener('submit', event => {
    if (event.submitter?.hasAttribute('data-draft-trip-action')) return;
    for (const field of formFields(form)) {
      if (field.classList.contains('pax-name')) field.value = normalizeName(field.value);
      validate(field);
    }
    for (const input of form.querySelectorAll('.pax-seat')) {
      const valid = sharing(passengerCard(input)) || (isAutomaticLeg(input.dataset.leg) && input.value === 'AUTO')
        || selectedSeat(input);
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
