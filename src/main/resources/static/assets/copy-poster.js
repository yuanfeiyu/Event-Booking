document.querySelectorAll("[data-poster-url]").forEach(button => {
    const label = button.textContent;
    button.addEventListener("click", async () => {
        const url = button.dataset.posterUrl;
        try {
            await navigator.clipboard.writeText(url);
            button.textContent = "链接已复制";
            setTimeout(() => button.textContent = label, 2000);
        } catch {
            // 局域网 HTTP 页面可能无法使用剪贴板 API。
            window.prompt("请手动复制海报链接", url);
        }
    });
});
