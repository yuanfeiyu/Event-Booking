document.querySelectorAll("[data-series]").forEach(element => {
    const data = JSON.parse(element.dataset.series);
    const trend = element.id === "trend";
    if (!Object.values(data).some(Number)) {
        element.textContent = trend ? "近 7 天暂无报名记录" : "创建活动后可查看类型分布";
        return;
    }
    const chart = echarts.init(element);
    chart.setOption({
        color: ["#2563eb", "#14b8a6", "#f59e0b", "#8b5cf6"],
        textStyle: {fontFamily: "Noto Sans SC Variable, sans-serif", color: "#64748b"},
        tooltip: {trigger: trend ? "axis" : "item", renderMode: "richText"},
        ...(trend ? {
            grid: {left: 32, right: 24, top: 20, bottom: 32},
            xAxis: {type: "category", data: Object.keys(data).map(date => date.slice(5).replace("-", "/")),
                boundaryGap: false, axisTick: {show: false}, axisLine: {show: false}},
            yAxis: {type: "value", minInterval: 1, splitLine: {lineStyle: {type: "dashed", color: "#e2e8f0"}}},
            series: [{name: "报名人次", type: "line", data: Object.values(data), symbolSize: 8, lineStyle: {width: 3},
                areaStyle: {color: new echarts.graphic.LinearGradient(0,0,0,1,[
                    {offset:0,color:"#93c5fd99"}, {offset:1,color:"#eff6ff33"}])}}]
        } : {
            legend: {bottom: 0, icon: "circle", itemWidth: 9, itemHeight: 9},
            series: [{name: "活动数", type: "pie", center: ["50%", "42%"], radius: ["44%", "70%"],
                label: {show: false}, itemStyle: {borderWidth: 2, borderColor: "white", borderRadius: 4},
                data: Object.entries(data).map(([name, value]) => ({name, value}))}]
        })
    });
    new ResizeObserver(() => chart.resize()).observe(element);
});
