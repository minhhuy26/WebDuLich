document.querySelectorAll('[data-appointment-date]').forEach(input => {
    const preview = document.getElementById(input.dataset.appointmentDate);
    const showDate = () => {
        const match = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}:\d{2})/.exec(input.value);
        preview.textContent = match
            ? match[4] + ' · ngày ' + Number(match[3]) + ' tháng ' + Number(match[2]) + ' năm ' + match[1]
            : '';
    };
    input.addEventListener('input', showDate);
    showDate();
});
