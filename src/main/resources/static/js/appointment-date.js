function nextWorkingDate(officeDate) {
    const next = new Date(`${officeDate}T00:00:00Z`);
    next.setUTCDate(next.getUTCDate() + 1);
    if (next.getUTCDay() === 0) next.setUTCDate(next.getUTCDate() + 1);
    return next.toISOString().slice(0, 10);
}

function vietnameseDate(isoDate) {
    return isoDate.split('-').reverse().join('/');
}

function showVietnameseDate(calendar, day, onChange) {
    const text = calendar.querySelector('[data-appointment-date-text]');
    const button = calendar.querySelector('.date-picker-button');
    text.id = day.id + '-display';
    day.labels[0].htmlFor = text.id;
    day.setAttribute('aria-label', button.getAttribute('aria-label'));
    text.required = day.required;
    day.required = false;
    calendar.classList.add('enhanced');
    text.hidden = button.hidden = false;

    function validateDate() {
        const incomplete = text.value && !day.value;
        text.setCustomValidity(incomplete ? 'Nhập ngày hợp lệ theo định dạng dd/mm/yyyy.' : day.validity.rangeUnderflow
            ? `Chọn ngày từ ${vietnameseDate(day.min)} trở đi.` : '');
    }

    function showCalendarDate() {
        text.value = vietnameseDate(day.value);
        validateDate();
    }

    text.addEventListener('input', () => {
        const match = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(text.value.trim());
        day.value = match ? `${match[3]}-${match[2]}-${match[1]}` : '';
        validateDate();
        onChange();
    });
    function selectedFromCalendar() {
        if (text.value === vietnameseDate(day.value)) return;
        showCalendarDate();
        onChange();
    }
    day.addEventListener('input', selectedFromCalendar);
    day.addEventListener('change', selectedFromCalendar);
    day.tabIndex = -1;
    if (typeof day.showPicker === 'function') button.addEventListener('click', () => day.showPicker());
    else {
        calendar.classList.add('native-trigger');
        button.tabIndex = -1;
    }
    showCalendarDate();
    return text;
}

for (const picker of document.querySelectorAll('[data-appointment-availability]')) {
    const value = picker.querySelector('[data-slot-value]');
    const day = picker.querySelector('[data-slot-date]');
    const time = picker.querySelector('[data-slot-time]');
    const status = picker.querySelector('[data-slot-status]');
    const previous = value.value;
    let pending;

    value.type = 'hidden';
    value.required = false;
    value.value = '';
    picker.querySelector('[data-slot-fallback]').hidden = true;
    picker.querySelector('[data-slot-controls]').hidden = false;
    day.value = previous ? previous.slice(0, 10) : nextWorkingDate(day.min);
    day.disabled = false;

    function selectTime() {
        value.value = day.value && time.value ? `${day.value}T${time.value}` : '';
    }

    async function loadTimes(selected = '') {
        if (pending) pending.abort();
        time.replaceChildren(new Option('Chọn giờ hẹn', ''));
        time.disabled = true;
        selectTime();
        if (!day.value || !day.validity.valid) {
            status.textContent = 'Chọn ngày hẹn để xem giờ còn trống.';
            return;
        }

        const request = new AbortController();
        pending = request;
        status.textContent = 'Đang tải giờ hẹn…';
        const url = new URL(picker.dataset.appointmentAvailability, location.href);
        url.searchParams.set('date', day.value);
        if (picker.dataset.appointmentBooking) url.searchParams.set('bookingCode', picker.dataset.appointmentBooking);
        try {
            const response = await fetch(url, { signal: request.signal, cache: 'no-store' });
            if (!response.ok) throw new Error('Availability request failed');
            const availability = await response.json();
            if (request.signal.aborted) return;
            for (const hour of availability.times) time.add(new Option(hour, hour));
            time.disabled = availability.times.length === 0;
            if (availability.times.includes(selected)) time.value = selected;
            selectTime();
            const displayDate = vietnameseDate(day.value);
            status.textContent = availability.message || `${displayDate} · ${availability.times.length} khung giờ còn trống.`;
        } catch (error) {
            if (request.signal.aborted) return;
            status.textContent = 'Chưa tải được giờ hẹn. Chọn lại ngày để thử lại.';
        }
    }

    const visibleDate = showVietnameseDate(picker.querySelector('[data-appointment-calendar]'), day, () => loadTimes());
    time.addEventListener('change', selectTime);
    picker.closest('form').addEventListener('submit', event => {
        if (value.value) return;
        event.preventDefault();
        if (time.disabled) visibleDate.focus();
        else time.reportValidity();
    });
    loadTimes(previous.slice(11, 16));
}

for (const calendar of document.querySelectorAll('[data-appointment-calendar]')) {
    if (calendar.closest('[data-appointment-availability]')) continue;
    showVietnameseDate(calendar, calendar.querySelector('[data-slot-date]'), () => {});
}
