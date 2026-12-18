(() => {
    if (new URLSearchParams(location.search).get('view') === 'code') document.body.classList.add('code-only');
    const el = id => document.getElementById(id);
    const code = el('code');
    let rotation, request, deadline, timer, stopped = false;
    const text = (id, value) => { el(id).textContent = value; };

    function clearScreen(message) {
        clearTimeout(timer);
        code.hidden = true;
        code.removeAttribute('src');
        el('live').hidden = true;
        el('message').hidden = false;
        text('message', message);
        for (const id of ['title', 'registered', 'attended', 'absent', 'rate', 'countdown', 'caption', 'phase', 'prompt']) {
            text(id, '');
        }
        el('progress').value = 0;
    }

    function tick() {
        const remaining = deadline - performance.now();
        if (remaining <= 0) {
            clearScreen('正在更新签到状态…');
            refresh();
            return;
        }
        if (!code.hidden) {
            const left = rotation - performance.now();
            if (left <= 0) {
                code.hidden = true;
                code.removeAttribute('src');
                text('rotation', '');
                refresh();
            } else {
                text('rotation', Math.ceil(left / 1000) + ' 秒后刷新');
            }
        }
        const seconds = Math.ceil(remaining / 1000);
        const time = [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60];
        text('countdown', time.map(part => String(part).padStart(2, '0')).join(':'));
        timer = setTimeout(tick, Math.min(remaining, 250));
    }

    function show(data, requestedAt) {
        clearTimeout(timer);
        const open = data.window === 'OPEN';
        const ended = data.window === 'ENDED';
        // The server sampled time after this request started. Never extend the window by network latency.
        deadline = requestedAt + data.remainingMs;
        if (!ended && deadline <= performance.now()) {
            clearScreen('正在更新签到状态…');
            timer = setTimeout(refresh, 100);
            return;
        }
        el('message').hidden = true;
        el('live').hidden = false;
        for (const id of ['title', 'registered', 'attended', 'absent', 'rate']) text(id, data[id]);
        text('phase', open ? '现场签到 · 签到中' : ended ? '签到已结束 · 最终结果' : '签到尚未开放');
        text('caption', data.registered && !data.absent ? '全部到场' : '到场率');
        el('progress').value = data.registered ? data.attended / data.registered : 0;
        el('local').hidden = !open || !data.localOnly;
        rotation = requestedAt + data.refreshMs;
        text('rotation', '');
        code.hidden = !open || rotation <= performance.now();
        if (open && code.hidden) setTimeout(refresh, 100);
        if (!code.hidden) {
            const source = 'data:image/png;base64,' + data.qr;
            if (code.src !== source) code.src = source;
        } else {
            code.removeAttribute('src');
        }
        text('prompt', open ? '扫码签到 · 距离结束' : ended ? '最终到场率' : '距离签到开放');
        if (ended) {
            text('countdown', data.rate);
        } else {
            tick();
        }
    }

    function finish(message, login = false) {
        stopped = true;
        clearInterval(poll);
        clearScreen(message);
        el('login').hidden = !login;
        el('back').hidden = login;
    }

    function lost() {
        if (stopped) return;
        request?.abort();
        clearScreen('连接异常，正在自动重连…');
    }

    async function refresh() {
        if (request || stopped) return;
        const controller = new AbortController();
        request = controller;
        const requestedAt = performance.now();
        const timeout = setTimeout(() => controller.abort(), 4500);
        try {
            const response = await fetch(el('screen').dataset.source, {
                signal: controller.signal, cache: 'no-store', redirect: 'manual'
            });
            if (response.type === 'opaqueredirect' || [401, 403].includes(response.status)) {
                return finish('登录已失效，请重新登录', true);
            }
            if (response.status === 404) return finish('活动不可用');
            if (!response.ok) throw new Error();
            const data = await response.json();
            if (!controller.signal.aborted) show(data, requestedAt);
        } catch {
            lost();
        } finally {
            clearTimeout(timeout);
            request = null;
        }
    }

    el('fullscreen').addEventListener('click', async () => {
        try {
            if (document.fullscreenElement) await document.exitFullscreen();
            else await document.documentElement.requestFullscreen();
        } catch {
            text('fullscreen', '请使用浏览器全屏');
        }
    });
    document.addEventListener('fullscreenchange', () => {
        text('fullscreen', document.fullscreenElement ? '退出全屏' : '全屏展示');
    });
    window.addEventListener('offline', lost);
    window.addEventListener('online', refresh);
    window.addEventListener('pagehide', lost);
    window.addEventListener('pageshow', refresh);
    const poll = setInterval(refresh, 5000);
    refresh();
})();
