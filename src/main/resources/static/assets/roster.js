document.querySelectorAll('[data-mobile-url]').forEach(button => {
    const number = button.previousElementSibling;
    const masked = number.textContent;
    const error = document.getElementById('mobile-error');
    function hide() {
        number.textContent = masked;
        button.textContent = '查看';
    }
    button.addEventListener('click', async () => {
        error.textContent = '';
        if (number.textContent !== masked) return hide();
        button.disabled = true;
        try {
            const response = await fetch(button.dataset.mobileUrl, {cache: 'no-store', redirect: 'error'});
            if (!response.ok) throw new Error();
            const value = await response.text();
            if (!/^1\d{10}$/.test(value)) throw new Error();
            number.textContent = value;
            button.textContent = '隐藏';
        } catch {
            error.textContent = '无法查看号码，请检查网络和登录状态。';
        } finally {
            button.disabled = false;
        }
    });
    window.addEventListener('pagehide', hide);
});

function setupCorrections(dialog) {
    const serverOffset = Number(dialog.dataset.now) - performance.now();
    const form = dialog.querySelector('form');
    const fields = form.elements;
    const submit = form.querySelector('[type=submit]');
    const error = dialog.querySelector('#correction-error');
    const timeline = dialog.querySelector('#timeline');
    const format = value => value.replace('T', ' ').slice(0, 19);
    const labels = {SCAN:'扫码签到', LEGACY:'扫码签到（旧版本迁入）', MANUAL:'管理员补签', REVOKE:'撤销签到'};
    let request;
    dialog.querySelectorAll('[data-close]').forEach(button => button.onclick = () => dialog.close());
    dialog.addEventListener('close', () => request?.abort());

    async function loadHistory(url) {
        request = new AbortController();
        timeline.textContent = '正在加载…';
        try {
            const response = await fetch(url, {cache:'no-store', redirect:'error', signal:request.signal});
            if (!response.ok) throw new Error();
            const events = await response.json();
            timeline.textContent = events.length ? '' : '暂无操作记录。';
            for (const item of events) {
                const row = document.createElement('li');
                const heading = document.createElement('strong');
                heading.textContent = labels[item.actionType] + ' · ' + format(item.operatedAt);
                row.append(heading, document.createElement('br'), '到场时间 ' + format(item.checkedInAt));
                if (item.operatorName) row.append(document.createElement('br'), item.operatorName + ' · ' + item.reason);
                timeline.append(row);
            }
        } catch (ex) {
            if (ex.name !== 'AbortError') timeline.textContent = '加载失败，请刷新页面检查登录状态。';
        }
    }

    document.querySelectorAll('[data-action]').forEach(button => button.addEventListener('click', () => {
        const row = button.closest('tr');
        const cell = button.closest('td');
        const action = button.dataset.action;
        const manual = action === 'MANUAL';
        const history = action === 'HISTORY';
        form.reset();
        form.hidden = history;
        timeline.hidden = !history;
        error.textContent = '';
        dialog.querySelector('h2').textContent = button.textContent;
        dialog.querySelector('#participant').textContent = ['姓名','学院','签到状态','首次签到时间']
            .map(label => row.querySelector('[data-label="' + label + '"]').textContent.trim()).join(' · ');
        dialog.showModal();
        if (history) return loadHistory(cell.dataset.url);
        form.setAttribute('action', cell.dataset.url);
        fields.namedItem('action').value = action;
        fields.revision.value = cell.dataset.version;
        fields.arrival.disabled = !manual;
        dialog.querySelector('#arrival-field').hidden = !manual;
        dialog.querySelector('#revoke-message').hidden = manual;
        submit.className = 'button ' + (manual ? 'button-primary' : 'button-danger');
        submit.textContent = manual ? '确认补签' : '确认撤销';
        if (manual) {
            const now = new Date(serverOffset + performance.now() + 8 * 3600000).toISOString().slice(0, 19);
            const {start, end, open} = dialog.dataset;
            const minimum = [open, cell.dataset.registered].sort().pop();
            fields.arrival.min = minimum.slice(0, 19);
            fields.arrival.max = (now < end ? now : end).slice(0, 19);
            fields.arrival.value = now >= end ? start.slice(0, 19) : now;
            if (now < open) error.textContent = '签到窗口尚未开放，暂时不能补签。';
        }
    }));

    dialog.addEventListener('cancel', event => { if (submit.disabled) event.preventDefault(); });
    form.addEventListener('submit', async event => {
        event.preventDefault();
        if (submit.disabled) return;
        if (!fields.reason.value.trim()) {
            error.textContent = '请填写操作原因。';
            return;
        }
        const controls = dialog.querySelectorAll('button');
        controls.forEach(button => button.disabled = true);
        error.textContent = '';
        try {
            const response = await fetch(form.getAttribute('action'), {
                method:'POST', body:new URLSearchParams(new FormData(form)), redirect:'error'
            });
            if (response.status === 204) return location.reload();
            error.textContent = ({
                409:'签到状态已变化，请刷新名单后重试。',
                422:'请核对到场时间，不能早于报名、超出签到窗口或晚于当前时间。',
                404:'活动或报名不可用，请刷新名单。',
                400:'请检查时间和原因格式。'
            })[response.status] || '请刷新页面并检查登录状态。';
        } catch {
            error.textContent = '未能确认操作结果，请刷新名单核对。';
        } finally {
            controls.forEach(button => button.disabled = false);
        }
    });
}
const correction = document.getElementById('correction');
if (correction) setupCorrections(correction);
