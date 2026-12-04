// Keep the native calendar and its ISO form value. The editable text always uses day/month/year.
for (const form of document.querySelectorAll('form[data-travel-dates]')) {
  const outbound = form.elements.departureDate;
  const inbound = form.elements.returnDate;
  const returnText = inbound.closest('.home-date').querySelector('.date-text');
  returnText.required = inbound.required;

  function updateConstraints() {
    if (outbound) {
      const returnGroup = inbound.closest('fieldset');
      returnGroup.hidden = returnGroup.disabled = form.elements.roundTrip.value !== 'true';
      inbound.min = outbound.value > outbound.min ? outbound.value : outbound.min;
    }
    for (const date of [outbound, inbound]) {
      if (!date || !date.value) continue;
      const text = date.closest('.home-date').querySelector('.date-text');
      text.setCustomValidity(date.validity.rangeUnderflow
        ? 'Vui lòng chọn ngày từ ' + date.min.split('-').reverse().join('/') + '.'
        : '');
    }
  }

  for (const native of form.querySelectorAll('.home-date input[type="date"]')) {
    const wrapper = native.closest('.home-date');
    const text = wrapper.querySelector('.date-text');
    const button = wrapper.querySelector('.date-picker-button');
    text.id = native.id + 'Text';
    native.labels[0].htmlFor = text.id;
    native.setAttribute('aria-label', button.getAttribute('aria-label'));
    wrapper.classList.add('enhanced');
    text.hidden = false;
    button.hidden = false;

    function displayDate() {
      text.value = native.value ? native.value.split('-').reverse().join('/') : '';
      text.setCustomValidity('');
      updateConstraints();
    }
    text.addEventListener('input', () => {
      const match = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(text.value);
      // The date control rejects impossible dates, including 29 February in a non-leap year.
      native.value = match ? match[3] + '-' + match[2] + '-' + match[1] : '';
      text.setCustomValidity(text.value && !native.value ? 'Nhập ngày hợp lệ theo định dạng dd/mm/yyyy.' : '');
      updateConstraints();
    });
    native.addEventListener('input', displayDate);
    native.addEventListener('change', displayDate);
    if (typeof native.showPicker === 'function') {
      native.tabIndex = -1;
      button.addEventListener('click', () => native.showPicker());
    } else {
      // Let the platform handle a tap directly on its date control.
      wrapper.classList.add('native-trigger');
      button.tabIndex = -1;
    }
    window.addEventListener('pageshow', event => {
      if (event.persisted) updateConstraints();
      else if (native.value) displayDate();
    });
    displayDate();
  }
  form.addEventListener('change', updateConstraints);
}
