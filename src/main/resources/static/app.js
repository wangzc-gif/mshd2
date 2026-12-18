const { createApp } = Vue;

const app = createApp({
  data() {
    return {
      ready: false,
      user: null,
      loginForm: { username: 'admin', password: 'admin123' },
      loginLoading: false,
      loginError: '',
      demoAccounts: [
        { label: '系统管理员', username: 'admin', password: 'admin123' },
        { label: '数据管理员', username: 'dataadmin', password: 'data123' },
        { label: '可视化分析员', username: 'analyst', password: 'analyst123' },
        { label: '数据提供方', username: 'provider', password: 'provider123' },
        { label: '数据请求方', username: 'requester', password: 'requester123' }
      ],
      page: 'dashboard',
      menus: [
        { id: 'dashboard', label: '态势总览', icon: '◈', roles: ['ADMIN', 'DATA_ADMIN', 'ANALYST', 'PROVIDER', 'REQUESTER'] },
        { id: 'data', label: '数据管理', icon: '▤', roles: ['ADMIN', 'DATA_ADMIN', 'ANALYST', 'PROVIDER', 'REQUESTER'] },
        { id: 'import', label: '数据接入', icon: '⇪', roles: ['ADMIN', 'DATA_ADMIN', 'PROVIDER'] },
        { id: 'codec', label: '编码解码', icon: '⌗', roles: ['ADMIN', 'DATA_ADMIN', 'PROVIDER'] },
        { id: 'retention', label: '生命周期', icon: '◷', roles: ['ADMIN', 'DATA_ADMIN'] },
        { id: 'sources', label: '来源字典', icon: '⚙', roles: ['ADMIN', 'DATA_ADMIN'] },
        { id: 'api', label: '数据接口', icon: '⇄', roles: ['ADMIN', 'DATA_ADMIN', 'ANALYST', 'PROVIDER', 'REQUESTER'] },
        { id: 'users', label: '用户管理', icon: '◉', roles: ['ADMIN'] }
      ],
      pages: {
        dashboard: { title: '态势总览', subtitle: '多源灾情数据的一体化汇聚与可视化' },
        data: { title: '数据管理', subtitle: '检索、查看并管理已解码的灾情数据' },
        import: { title: '数据接入', subtitle: '接入文本、图像、音频、视频等多源数据' },
        codec: { title: '编码解码', subtitle: '生成与解析 36 位一体化编码' },
        retention: { title: '生命周期', subtitle: '时效性存储、旧数据淘汰与清理记录' },
        sources: { title: '来源字典', subtitle: '扩展数据来源并维护来源码表' },
        api: { title: '数据接口', subtitle: '外部请求方与数据提供方的开放接口' },
        users: { title: '用户管理', subtitle: '维护账号、角色和 API Key' }
      },
      dicts: { sources: [], carriers: [], categories: [], indicators: [], provinces: [], regions: [] },
      dashboard: null,
      charts: { map: null, category: null, trend: null, source: null, carrier: null },
      chinaReady: false,
      records: { items: [], total: 0, page: 1, size: 10 },
      filters: { keyword: '', source: '', carrier: '', category: '', province: '', from: '', to: '' },
      detail: null,
      history: [],
      imp: { tab: 'text', textFile: null, mediaFiles: [], description: '', report: null, loading: false, resetLoading: false },
      codec: {
        tab: 'decode',
        decodeId: '',
        decoded: null,
        encoded: null,
        form: {
          geoCode: '632626200206',
          eventTime: '2021-05-22T02:04',
          sourceCode: '101',
          carrierCode: '0',
          categoryCode: '302',
          indicatorCode: '001',
          description: '砖木房屋一般损坏面积'
        }
      },
      retention: { config: null, stats: null, logs: [], cleanupResult: null, loading: false },
      sourceForm: { majorCode: '4', majorName: '承载体基础数据', subCode: '01', subName: '房屋建筑' },
      users: [],
      userForm: { username: '', password: '', displayName: '', role: 'DATA_ADMIN' },
      apiTest: null,
      toast: { show: false, message: '', type: 'success', timer: null },
      origin: window.location.origin
    };
  },
  computed: {
    currentMenu() {
      if (!this.user) return [];
      return this.menus.filter(m => m.roles.includes(this.user.role));
    },
    pageTitle() {
      return this.pages[this.page]?.title || 'MSHD 2.0';
    },
    pageSubtitle() {
      return this.pages[this.page]?.subtitle || '';
    },
    enabledSources() {
      return this.dicts.sources.filter(s => s.enabled);
    },
    filteredIndicators() {
      return this.dicts.indicators.filter(i => i.categoryCode === this.codec.form.categoryCode);
    },
    pageCount() {
      return Math.max(1, Math.ceil(this.records.total / this.records.size));
    },
    canImport() {
      return ['ADMIN', 'DATA_ADMIN', 'PROVIDER'].includes(this.user?.role);
    },
    canDelete() {
      return ['ADMIN', 'DATA_ADMIN'].includes(this.user?.role);
    },
    canManage() {
      return ['ADMIN', 'DATA_ADMIN'].includes(this.user?.role);
    },
    isAdmin() {
      return this.user?.role === 'ADMIN';
    }
  },
  methods: {
    async api(path, options = {}) {
      const opts = { credentials: 'same-origin', ...options };
      if (opts.body && !(opts.body instanceof FormData)) {
        opts.headers = { 'Content-Type': 'application/json', ...(opts.headers || {}) };
        if (typeof opts.body !== 'string') opts.body = JSON.stringify(opts.body);
      }
      const response = await fetch(path, opts);
      const text = await response.text();
      let data = null;
      if (text) {
        try { data = JSON.parse(text); } catch (e) { data = { error: text }; }
      }
      if (!response.ok) {
        if (response.status === 401 && path !== '/api/auth/me') {
          this.user = null;
        }
        throw new Error(data?.error || `请求失败（${response.status}）`);
      }
      return data;
    },
    async init() {
      try {
        const res = await this.api('/api/auth/me');
        if (res && res.user) {
          this.user = res.user;
          await this.loadDicts();
          await this.go('dashboard');
        }
      } catch (e) {
        // 未登录时停留在登录页
      } finally {
        this.ready = true;
      }
    },
    async login() {
      this.loginError = '';
      this.loginLoading = true;
      try {
        const res = await this.api('/api/auth/login', {
          method: 'POST',
          body: { username: this.loginForm.username, password: this.loginForm.password }
        });
        this.user = res.user;
        await this.loadDicts();
        await this.go('dashboard');
      } catch (e) {
        this.loginError = e.message || '登录失败';
      } finally {
        this.loginLoading = false;
      }
    },
    fillAccount(account) {
      this.loginForm.username = account.username;
      this.loginForm.password = account.password;
      this.loginError = '';
    },
    async logout() {
      try { await this.api('/api/auth/logout', { method: 'POST' }); } catch (e) { /* ignore */ }
      this.disposeCharts();
      this.user = null;
      this.detail = null;
      this.dashboard = null;
      this.records = { items: [], total: 0, page: 1, size: 10 };
      this.page = 'dashboard';
    },
    canAccess(page) {
      return this.currentMenu.some(m => m.id === page);
    },
    async go(page) {
      if (!this.canAccess(page)) return;
      if (this.page === 'dashboard' && page !== 'dashboard') {
        this.disposeCharts();
      }
      this.page = page;
      this.detail = null;
      await this.$nextTick();
      if (page === 'dashboard') await this.loadDashboard();
      if (page === 'data') await this.loadRecords(this.records.page || 1);
      if (page === 'retention') await this.loadRetention();
      if (page === 'sources') await this.loadDicts();
      if (page === 'users') await this.loadUsers();
    },
    async refreshCurrent() {
      if (this.page === 'dashboard') await this.loadDashboard();
      else if (this.page === 'data') await this.loadRecords(this.records.page);
      else if (this.page === 'retention') await this.loadRetention();
      else if (this.page === 'sources') await this.loadDicts();
      else if (this.page === 'api') await this.testApi();
      else if (this.page === 'users') await this.loadUsers();
    },
    async loadDicts() {
      const data = await this.api('/api/dicts');
      this.dicts = data;
      if (!this.dicts.sources.find(s => s.code === this.codec.form.sourceCode && s.enabled)) {
        this.codec.form.sourceCode = this.enabledSources[0]?.code || '';
      }
      if (!this.dicts.categories.find(c => c.code === this.codec.form.categoryCode)) {
        this.codec.form.categoryCode = this.dicts.categories[0]?.code || '';
      }
      if (!this.filteredIndicators.find(i => i.indicatorCode === this.codec.form.indicatorCode)) {
        this.codec.form.indicatorCode = this.filteredIndicators[0]?.indicatorCode || '';
      }
    },
    async loadDashboard() {
      try {
        this.dashboard = await this.api('/api/dashboard');
        await this.$nextTick();
        await this.initCharts();
        this.renderCharts();
      } catch (e) {
        this.notify(e.message || '加载态势数据失败', 'error');
      }
    },
    async initCharts() {
      if (!window.echarts) return;
      if (!this.chinaReady) {
        try {
          const response = await fetch('/vendor/china.json');
          const geo = await response.json();
          echarts.registerMap('china', geo);
          this.chinaReady = true;
        } catch (e) {
          this.chinaReady = false;
        }
      }
      const refs = {
        map: 'mapChart',
        category: 'categoryChart',
        trend: 'trendChart',
        source: 'sourceChart',
        carrier: 'carrierChart'
      };
      Object.entries(refs).forEach(([key, refName]) => {
        const el = this.$refs[refName];
        if (el && !this.charts[key]) {
          this.charts[key] = Vue.markRaw(echarts.init(el));
        }
      });
      if (!this._resizeHandler) {
        this._resizeHandler = () => this.resizeCharts();
        window.addEventListener('resize', this._resizeHandler);
      }
    },
    resizeCharts() {
      Object.values(this.charts).forEach(chart => chart && chart.resize());
    },
    disposeCharts() {
      Object.keys(this.charts).forEach(key => {
        if (this.charts[key]) {
          this.charts[key].dispose();
          this.charts[key] = null;
        }
      });
    },
    renderCharts() {
      if (!this.dashboard || !window.echarts) return;
      const data = this.dashboard;
      const colors = ['#2563eb', '#f59e0b', '#10b981', '#8b5cf6', '#ef4444', '#06b6d4'];
      const tooltip = { trigger: 'axis', backgroundColor: '#0f172a', borderWidth: 0, textStyle: { color: '#fff' } };
      const grid = { left: 10, right: 18, top: 16, bottom: 8, containLabel: true };

      if (this.charts.map && this.chinaReady) {
        const provinceData = (data.byProvince || []).map(p => ({
          name: p.name,
          value: p.count,
          itemStyle: { areaColor: this.mapColor(p.count, Math.max(1, ...(data.byProvince || []).map(x => x.count))) }
        }));
        const max = Math.max(1, ...provinceData.map(p => p.value));
        this.charts.map.setOption({
          tooltip: {
            trigger: 'item',
            backgroundColor: '#0f172a',
            borderWidth: 0,
            textStyle: { color: '#fff' },
            formatter: p => `${p.name || '未知'}<br/>记录数：${p.value || 0}`
          },
          visualMap: {
            min: 0,
            max,
            left: 16,
            bottom: 12,
            text: ['高', '低'],
            computable: false,
            inRange: { color: ['#e8f1ff', '#8fb8ff', '#2563eb'] },
            textStyle: { color: '#6b7280' }
          },
          series: [{
            type: 'map',
            map: 'china',
            roam: false,
            zoom: 1.32,
            top: 12,
            bottom: 10,
            left: '10%',
            right: '10%',
            label: { show: false },
            itemStyle: { borderColor: '#ffffff', borderWidth: 1.2, areaColor: '#e9f0fb' },
            emphasis: { itemStyle: { areaColor: '#fbbf24' }, label: { show: true, color: '#111827' } },
            data: provinceData
          }]
        }, true);
      } else if (this.charts.map) {
        this.charts.map.setOption({
          graphic: {
            type: 'text',
            left: 'center',
            top: 'center',
            style: { text: '地图底图加载失败', fill: '#94a3b8', fontSize: 14 }
          }
        }, true);
      }

      if (this.charts.category) {
        const list = data.byCategory || [];
        this.charts.category.setOption({
          tooltip: { ...tooltip },
          grid: { ...grid },
          xAxis: { type: 'value', splitLine: { lineStyle: { color: '#eef2f7' } }, axisLabel: { color: '#94a3b8' } },
          yAxis: { type: 'category', inverse: true, data: list.map(i => i.name), axisLine: { show: false }, axisTick: { show: false }, axisLabel: { color: '#334155', fontSize: 12 } },
          series: [{
            type: 'bar',
            data: list.map(i => i.count),
            barWidth: 26,
            showBackground: true,
            backgroundStyle: { color: '#f1f5f9', borderRadius: 8 },
            itemStyle: { color: new echarts.graphic.LinearGradient(0, 0, 1, 0, [{ offset: 0, color: '#60a5fa' }, { offset: 1, color: '#2563eb' }]), borderRadius: [0, 8, 8, 0] },
            label: { show: true, position: 'right', color: '#334155', fontWeight: 600 }
          }]
        }, true);
      }

      if (this.charts.trend) {
        const list = data.trend || [];
        this.charts.trend.setOption({
          tooltip: { ...tooltip },
          grid: { ...grid, right: 36 },
          xAxis: { type: 'category', boundaryGap: false, data: list.map(i => i.month), axisLine: { lineStyle: { color: '#e2e8f0' } }, axisLabel: { color: '#94a3b8', hideOverlap: true } },
          yAxis: { type: 'value', minInterval: 1, splitLine: { lineStyle: { color: '#eef2f7' } }, axisLabel: { color: '#94a3b8' } },
          series: [{
            type: 'line',
            smooth: true,
            symbol: 'circle',
            symbolSize: 7,
            data: list.map(i => i.count),
            lineStyle: { width: 3, color: '#2563eb' },
            itemStyle: { color: '#2563eb', borderColor: '#fff', borderWidth: 2 },
            areaStyle: { color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [{ offset: 0, color: 'rgba(37,99,235,.25)' }, { offset: 1, color: 'rgba(37,99,235,.02)' }]) }
          }]
        }, true);
      }

      if (this.charts.source) {
        const list = data.bySource || [];
        this.charts.source.setOption({
          tooltip: { trigger: 'item', backgroundColor: '#0f172a', borderWidth: 0, textStyle: { color: '#fff' } },
          legend: { bottom: 0, icon: 'circle', itemWidth: 8, itemHeight: 8, textStyle: { color: '#64748b', fontSize: 11 } },
          color: colors,
          series: [{
            type: 'pie',
            radius: ['42%', '68%'],
            center: ['50%', '44%'],
            avoidLabelOverlap: true,
            itemStyle: { borderColor: '#fff', borderWidth: 3 },
            label: { show: false },
            data: list.map(i => ({ name: i.name, value: i.count }))
          }]
        }, true);
      }

      if (this.charts.carrier) {
        const list = data.byCarrier || [];
        this.charts.carrier.setOption({
          tooltip: { trigger: 'item', backgroundColor: '#0f172a', borderWidth: 0, textStyle: { color: '#fff' } },
          legend: { bottom: 0, icon: 'circle', itemWidth: 8, itemHeight: 8, textStyle: { color: '#64748b', fontSize: 11 } },
          color: colors,
          series: [{
            type: 'pie',
            radius: ['42%', '68%'],
            center: ['50%', '44%'],
            avoidLabelOverlap: true,
            itemStyle: { borderColor: '#fff', borderWidth: 3 },
            label: { show: false },
            data: list.map(i => ({ name: i.name, value: i.count }))
          }]
        }, true);
      }
    },
    async loadRecords(page = 1) {
      try {
        const params = new URLSearchParams();
        Object.entries(this.filters).forEach(([key, value]) => {
          if (value) params.set(key, value);
        });
        params.set('page', page);
        params.set('size', this.records.size);
        const data = await this.api('/api/records?' + params.toString());
        this.records = data;
      } catch (e) {
        this.notify(e.message || '加载数据失败', 'error');
      }
    },
    searchRecords() {
      this.loadRecords(1);
    },
    resetFilters() {
      this.filters = { keyword: '', source: '', carrier: '', category: '', province: '', from: '', to: '' };
      this.loadRecords(1);
    },
    async openDetail(id) {
      try {
        const [record, history] = await Promise.all([
          this.api('/api/records/' + id),
          this.api('/api/records/' + id + '/history')
        ]);
        this.detail = record;
        this.history = history.items || [];
      } catch (e) {
        this.notify(e.message || '加载详情失败', 'error');
      }
    },
    closeDetail() {
      this.detail = null;
      this.history = [];
    },
    async deleteRecord() {
      if (!this.detail) return;
      if (!confirm('确定删除这条记录吗？删除后历史仍会保留操作快照。')) return;
      try {
        await this.api('/api/records/' + this.detail.id, { method: 'DELETE' });
        this.notify('记录已删除');
        this.closeDetail();
        await this.loadRecords(this.records.page);
        if (this.page === 'dashboard') await this.loadDashboard();
      } catch (e) {
        this.notify(e.message || '删除失败', 'error');
      }
    },
    downloadTemplate() {
      window.location.href = '/api/import/template';
    },
    onTextFile(event) {
      this.imp.textFile = event.target.files && event.target.files[0] ? event.target.files[0] : null;
      this.imp.report = null;
    },
    onMediaFiles(event) {
      this.imp.mediaFiles = event.target.files ? Array.from(event.target.files) : [];
      this.imp.report = null;
    },
    async importText() {
      if (!this.imp.textFile) return;
      this.imp.loading = true;
      this.imp.report = null;
      try {
        const form = new FormData();
        form.append('file', this.imp.textFile);
        this.imp.report = await this.api('/api/import/text', { method: 'POST', body: form });
        this.notify(`导入完成：新增 ${this.imp.report.created}，更新 ${this.imp.report.updated}，失败 ${this.imp.report.failed}`);
        this.imp.textFile = null;
        if (this.$refs.textInput) this.$refs.textInput.value = '';
      } catch (e) {
        this.notify(e.message || '导入失败', 'error');
      } finally {
        this.imp.loading = false;
      }
    },
    async importMedia() {
      if (!this.imp.mediaFiles.length) return;
      this.imp.loading = true;
      this.imp.report = null;
      try {
        const form = new FormData();
        this.imp.mediaFiles.forEach(file => form.append('files', file));
        if (this.imp.description) form.append('description', this.imp.description);
        this.imp.report = await this.api('/api/import/media', { method: 'POST', body: form });
        this.notify(`上传完成：新增 ${this.imp.report.created}，更新 ${this.imp.report.updated}，失败 ${this.imp.report.failed}`);
        this.imp.mediaFiles = [];
        if (this.$refs.mediaInput) this.$refs.mediaInput.value = '';
      } catch (e) {
        this.notify(e.message || '上传失败', 'error');
      } finally {
        this.imp.loading = false;
      }
    },
    async resetDemo() {
      if (!confirm('将清空当前记录、历史和媒体文件，并重新载入演示数据。确定继续吗？')) return;
      this.imp.resetLoading = true;
      try {
        await this.api('/api/demo/reset', { method: 'POST' });
        this.notify('演示数据已重置');
        await this.loadDicts();
        await this.go('dashboard');
      } catch (e) {
        this.notify(e.message || '重置失败', 'error');
      } finally {
        this.imp.resetLoading = false;
      }
    },
    fillExample() {
      this.codec.decodeId = '632626200206202105220204001010302001';
      this.codec.decoded = null;
    },
    async decodeCode() {
      if (!this.codec.decodeId) {
        this.notify('请先输入 36 位编码', 'error');
        return;
      }
      try {
        this.codec.decoded = await this.api('/api/codec/decode', { method: 'POST', body: { id: this.codec.decodeId } });
      } catch (e) {
        this.notify(e.message || '解码失败', 'error');
      }
    },
    onCategoryChange() {
      if (!this.filteredIndicators.find(i => i.indicatorCode === this.codec.form.indicatorCode)) {
        this.codec.form.indicatorCode = this.filteredIndicators[0]?.indicatorCode || '';
      }
    },
    async encodeCode() {
      try {
        const f = this.codec.form;
        const disasterCode = f.categoryCode + f.indicatorCode;
        this.codec.encoded = await this.api('/api/codec/encode', {
          method: 'POST',
          body: {
            geoCode: f.geoCode,
            eventTime: f.eventTime,
            sourceCode: f.sourceCode,
            carrierCode: f.carrierCode,
            disasterCode
          }
        });
      } catch (e) {
        this.notify(e.message || '编码失败', 'error');
      }
    },
    async saveEncoded() {
      if (!this.codec.encoded) return;
      try {
        await this.api('/api/records', {
          method: 'POST',
          body: { id: this.codec.encoded.id, description: this.codec.form.description }
        });
        this.notify('已保存为文字记录');
        await this.loadDashboard();
      } catch (e) {
        this.notify(e.message || '保存失败', 'error');
      }
    },
    async loadRetention() {
      try {
        const [config, logs, stats] = await Promise.all([
          this.api('/api/retention'),
          this.api('/api/retention/logs'),
          this.api('/api/dashboard')
        ]);
        this.retention.config = config;
        this.retention.logs = logs.items || [];
        this.retention.stats = stats.totals;
      } catch (e) {
        this.notify(e.message || '加载生命周期配置失败', 'error');
      }
    },
    async saveRetention() {
      try {
        this.retention.config = await this.api('/api/retention', {
          method: 'PUT',
          body: {
            enabled: this.retention.config.enabled,
            retentionDays: this.retention.config.retentionDays,
            maxRecords: this.retention.config.maxRecords,
            timeBasis: this.retention.config.timeBasis
          }
        });
        this.notify('淘汰策略已保存');
      } catch (e) {
        this.notify(e.message || '保存失败', 'error');
      }
    },
    async runCleanup() {
      this.retention.loading = true;
      try {
        this.retention.cleanupResult = await this.api('/api/retention/cleanup', {
          method: 'POST',
          body: { reason: '手动触发' }
        });
        this.notify(this.retention.cleanupResult.message);
        await this.loadRetention();
        if (this.dashboard) this.dashboard = await this.api('/api/dashboard');
      } catch (e) {
        this.notify(e.message || '清理失败', 'error');
      } finally {
        this.retention.loading = false;
      }
    },
    async addSource() {
      try {
        await this.api('/api/sources', { method: 'POST', body: this.sourceForm });
        this.notify('来源已新增');
        this.sourceForm.subCode = '';
        this.sourceForm.subName = '';
        await this.loadDicts();
      } catch (e) {
        this.notify(e.message || '新增失败', 'error');
      }
    },
    async toggleSource(source) {
      try {
        await this.api('/api/sources/' + source.code, {
          method: 'PUT',
          body: { enabled: !source.enabled }
        });
        this.notify(source.enabled ? '来源已停用' : '来源已启用');
        await this.loadDicts();
      } catch (e) {
        this.notify(e.message || '操作失败', 'error');
      }
    },
    async loadUsers() {
      try {
        const data = await this.api('/api/users');
        this.users = data.items || [];
      } catch (e) {
        this.notify(e.message || '加载用户失败', 'error');
      }
    },
    async addUser() {
      try {
        await this.api('/api/users', { method: 'POST', body: this.userForm });
        this.notify('用户已创建');
        this.userForm = { username: '', password: '', displayName: '', role: 'DATA_ADMIN' };
        await this.loadUsers();
      } catch (e) {
        this.notify(e.message || '创建用户失败', 'error');
      }
    },
    async toggleUser(user) {
      try {
        await this.api('/api/users/' + user.id, { method: 'PUT', body: { enabled: !user.enabled } });
        this.notify(user.enabled ? '账号已停用' : '账号已启用');
        await this.loadUsers();
      } catch (e) {
        this.notify(e.message || '操作失败', 'error');
      }
    },
    async resetUserPassword(user) {
      const password = prompt('请输入 ' + user.username + ' 的新密码（至少 6 位）');
      if (password == null) return;
      if (password.length < 6) {
        this.notify('新密码至少 6 位', 'error');
        return;
      }
      try {
        await this.api('/api/users/' + user.id + '/reset-password', { method: 'POST', body: { password } });
        this.notify('密码已重置');
      } catch (e) {
        this.notify(e.message || '重置密码失败', 'error');
      }
    },
    async regenerateUserKey(user) {
      if (!confirm('重新生成后，旧 API Key 会立即失效。确定继续吗？')) return;
      try {
        await this.api('/api/users/' + user.id + '/api-key', { method: 'POST' });
        this.notify('API Key 已重新生成');
        await this.loadUsers();
      } catch (e) {
        this.notify(e.message || '生成失败', 'error');
      }
    },
    isCurrentUser(user) {
      return this.user && this.user.id === user.id;
    },
    keyHint(key) {
      if (!key) return '—';
      return key.length > 18 ? `${key.slice(0, 12)}…${key.slice(-4)}` : key;
    },
    async testApi() {
      if (!this.user?.apiKey) {
        this.notify('当前账号没有 API Key', 'error');
        return;
      }
      try {
        const response = await fetch('/api/v1/records?page=1&size=2', {
          headers: { 'X-API-Key': this.user.apiKey }
        });
        const data = await response.json();
        this.apiTest = JSON.stringify(data, null, 2);
        if (!response.ok) this.notify(data.error || '接口测试失败', 'error');
      } catch (e) {
        this.notify('接口测试失败：' + e.message, 'error');
      }
    },
    async copy(text) {
      if (!text) return;
      try {
        await navigator.clipboard.writeText(text);
        this.notify('已复制到剪贴板');
      } catch (e) {
        const input = document.createElement('textarea');
        input.value = text;
        document.body.appendChild(input);
        input.select();
        document.execCommand('copy');
        document.body.removeChild(input);
        this.notify('已复制到剪贴板');
      }
    },
    notify(message, type = 'success') {
      this.toast.message = message;
      this.toast.type = type;
      this.toast.show = true;
      if (this.toast.timer) clearTimeout(this.toast.timer);
      this.toast.timer = setTimeout(() => { this.toast.show = false; }, 3200);
    },
    formatTime(value) {
      if (!value) return '—';
      const s = String(value).replace('T', ' ');
      return s.length >= 16 ? s.slice(0, 16) : s;
    },
    formatBytes(bytes) {
      const n = Number(bytes || 0);
      if (n <= 0) return '0 B';
      const units = ['B', 'KB', 'MB', 'GB'];
      let value = n;
      let index = 0;
      while (value >= 1024 && index < units.length - 1) {
        value /= 1024;
        index++;
      }
      return `${value.toFixed(index === 0 ? 0 : 1)} ${units[index]}`;
    },
    shortId(id) {
      if (!id) return '—';
      return id.length > 18 ? `${id.slice(0, 6)}…${id.slice(-6)}` : id;
    },
    provinceWidth(count) {
      const counts = (this.dashboard?.byProvince || []).map(p => p.count);
      const max = Math.max(1, ...counts);
      return `${Math.max(8, Math.round(count / max * 100))}%`;
    },
    mapColor(value, max) {
      const ratio = max <= 0 ? 0 : Math.min(1, Math.max(0, value / max));
      const from = [232, 241, 255];
      const to = [37, 99, 235];
      const color = from.map((v, i) => Math.round(v + (to[i] - v) * ratio));
      return `rgb(${color.join(',')})`;
    },
    prettyJson(value) {
      if (!value) return '';
      try {
        return JSON.stringify(JSON.parse(value), null, 2);
      } catch (e) {
        return value;
      }
    },
    actionLabel(action) {
      const map = { CREATE: '创建', UPDATE: '更新', DELETE: '删除', EVICT: '淘汰' };
      return map[action] || action;
    },
    roleLabel(role) {
      const map = { ADMIN: '系统管理员', DATA_ADMIN: '数据管理员', ANALYST: '可视化分析员', PROVIDER: '数据提供方', REQUESTER: '数据请求方' };
      return map[role] || role;
    }
  },
  async mounted() {
    await this.init();
  },
  beforeUnmount() {
    this.disposeCharts();
    if (this._resizeHandler) {
      window.removeEventListener('resize', this._resizeHandler);
    }
  }
});

app.mount('#app');
