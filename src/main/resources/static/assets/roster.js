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
