(() => {
    const report = document.getElementById('report');
    if (!report) return;
    const data = JSON.parse(report.dataset.report);
    const colors = ['#2563eb', '#0d9488', '#f59e0b', '#8b5cf6'];
    const valueAxis = {type: 'value', minInterval: 1, splitLine: {lineStyle: {color: '#e2e8f0', type: 'dashed'}}};
    const grid = {top: 18, left: 10, right: 38, bottom: 6, containLabel: true};
    function render(id, rows, options) {
        const node = document.getElementById(id);
        if (!rows.length) {
            node.textContent = '所选时间内暂无数据';
            return;
        }
        const chart = echarts.init(node);
        chart.setOption({
            color: colors, useUTC: true, animationDuration: 350,
            textStyle: {fontFamily: 'Noto Sans SC Variable, sans-serif', color: '#64748b'},
            ...options,
            tooltip: {trigger: 'axis', confine: true, ...options.tooltip, renderMode: 'richText'}
        });
        new ResizeObserver(() => chart.resize()).observe(node);
        return chart;
    }

    function trend() {
        const rows = data.trend;
        if (!rows.length) return render('daily', rows, {});
        const first = Date.parse(report.dataset.start || rows[0].date);
        const last = Date.parse(report.dataset.end || rows.at(-1).date);
        const day = 86400000;
        const counts = new Map(rows.map(row => [Date.parse(row.date), row]));
        const days = new Set([first, last]);
        // Add zeros on either side of each point so long empty intervals stay flat.
        for (const date of counts.keys()) {
            for (const value of [date - day, date, date + day]) {
                if (first <= value && value <= last) days.add(value);
            }
        }
        const dates = Array.from(days).sort((a, b) => a - b);
        const iso = t => new Date(t).toISOString().slice(0, 10);
        const single = first === last;
        const chart = render('daily', rows, {
            grid: {...grid, top: 50, right: 22}, legend: {top: 0, icon: 'circle'},
            tooltip: {show: false},
            dataZoom: last - first > 180 * day ? [{type: 'inside', filterMode: 'none', minValueSpan: day}] : [],
            xAxis: {type: 'time', min: single ? first - day : first, max: single ? last + day : last,
                minInterval: day, splitNumber: 5, axisLabel: {hideOverlap: true, formatter: t => single && t !== first ? '' : last - first > 366 * day ? iso(t) : iso(t).slice(5)}},
            yAxis: valueAxis,
            series: ['registrations', 'attendances'].map((key, index) => ({
                name: index ? '签到人次' : '报名人次', type: 'line', symbolSize: 7, lineStyle: {width: 3},
                data: dates.map(date => [date, counts.get(date)?.[key] ?? 0])
            }))
        });
        // Axis tooltips snap to the nearest recorded point. Map pixels to days even inside long zero intervals.
        const tip = document.createElement('div');
        tip.className = 'daily-tip';
        tip.hidden = true;
        chart.getDom().appendChild(tip);
        chart.getZr().on('mousemove', ({offsetX: x, offsetY: y}) => {
            tip.hidden = !chart.containPixel({gridIndex: 0}, [x, y]);
            if (tip.hidden) return;
            const instant = chart.convertFromPixel({xAxisIndex: 0}, x);
            const date = single ? first : Math.round(instant / day) * day;
            const row = counts.get(date);
            tip.textContent = iso(date) + '\n报名人次  ' + (row?.registrations ?? 0) +
                    '\n签到人次  ' + (row?.attendances ?? 0);
            tip.style.left = (x + tip.offsetWidth + 12 < chart.getWidth() ? x + 12 : x - tip.offsetWidth - 12) + 'px';
            tip.style.top = Math.min(y, chart.getHeight() - tip.offsetHeight) + 'px';
        });
        chart.getZr().on('globalout', () => { tip.hidden = true; });
        chart.on('datazoom', () => { tip.hidden = true; });
    }

    function distribution() {
        const types = Object.entries(data.types).map(([name, value]) => ({name, value}));
        render('distribution', types, {
            tooltip: {trigger: 'item', formatter: '{b}  {c} 场 · {d}%'}, legend: {bottom: 0, icon: 'circle'},
            series: [{type: 'pie', center: ['50%', '43%'], radius: ['42%', '66%'],
                label: {formatter: '{d}%', color: '#475569'}, labelLine: {length: 7, length2: 5},
                itemStyle: {borderColor: 'white', borderWidth: 2, borderRadius: 4}, data: types}]
        });
    }

    const wrap = title => Array.from(title).reduce((s, c, i) => s + (i && i % 16 === 0 ? '\n' : '') + c, '');
    function bars(id, rows, name, color) {
        const ranked = id === 'popular';
        render(id, rows, {
            grid,
            tooltip: {formatter: ([p]) => {
                const item = rows[p.dataIndex];
                return (ranked ? wrap(item.title) + '\n' + item.date : item.name) + '\n' + name + '  ' + p.value;
            }},
            xAxis: valueAxis,
            yAxis: {type: 'category', inverse: true,
                data: rows.map((item, i) => ranked ? (i + 1) + '. ' + item.title : item.name),
                axisLabel: {width: ranked ? 110 : 76, overflow: 'truncate', interval: 0},
                axisTick: {show: false}, axisLine: {show: false}},
            series: [{type: 'bar', name, barMaxWidth: 18, itemStyle: {color, borderRadius: [0,5,5,0]},
                label: {show: true, position: 'right'}, data: rows.map(item => ranked ? item.registered : item.value)}]
        });
    }

    function rates() {
        const rows = data.recent;
        render('rates', rows, {
            grid: {...grid, top: 32, right: 8},
            tooltip: {formatter: ([p]) => {
                const item = rows[p.dataIndex];
                return wrap(item.title) + '\n' + item.date + '\n已签到 / 已报名  ' + item.attended + ' / ' +
                        item.registered + '\n到场率  ' + item.rate;
            }},
            xAxis: {type: 'category', data: rows.map(item => item.title),
                axisLabel: {width: 78, interval: 0, overflow: 'truncate', rotate: 25}},
            yAxis: {...valueAxis, max: 100, axisLabel: {formatter: '{value}%'}},
            series: [{type: 'bar', barMaxWidth: 50, itemStyle: {borderRadius: [6,6,0,0]},
                label: {show: true, position: 'top', formatter: p => rows[p.dataIndex].rate},
                data: rows.map(item => item.percentage ?? 0)}],
            media: [{query: {maxWidth: 680}, option: {
                xAxis: {axisLabel: {rotate: 65, width: 68}},
                series: [{label: {rotate: 90, align: 'left', verticalAlign: 'middle', position: 'top', fontSize: 10}}],
                grid: {top: 66}
            }}]
        });
    }

    trend();
    distribution();
    bars('popular', data.popular, '累计报名', colors[0]);
    bars('colleges', data.colleges, '报名人次', colors[1]);
    rates();
})();
