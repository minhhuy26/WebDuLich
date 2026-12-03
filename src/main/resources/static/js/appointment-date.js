const officeDate = new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit'
}).format(new Date());

function nextWorkingDate() {
    const next = new Date(`${officeDate}T00:00:00Z`);
    next.setUTCDate(next.getUTCDate() + 1);
    if (next.getUTCDay() === 0) next.setUTCDate(next.getUTCDate() + 1);
    return next.toISOString().slice(0, 10);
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
    day.min = officeDate;
    day.value = previous.slice(0, 10) >= officeDate ? previous.slice(0, 10) : nextWorkingDate();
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
            const displayDate = day.value.split('-').reverse().join('/');
            status.textContent = availability.message || `${displayDate} · ${availability.times.length} khung giờ còn trống.`;
        } catch (error) {
            if (request.signal.aborted) return;
            status.textContent = 'Chưa tải được giờ hẹn. Chọn lại ngày để thử lại.';
        }
    }

    day.addEventListener('input', () => loadTimes());
    time.addEventListener('change', selectTime);
    picker.closest('form').addEventListener('submit', event => {
        if (value.value) return;
        event.preventDefault();
        if (time.disabled) day.focus();
        else time.reportValidity();
    });
    loadTimes(previous.slice(11, 16));
}
