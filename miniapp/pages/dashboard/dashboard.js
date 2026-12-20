// pages/dashboard/dashboard.js
const { get } = require('../../utils/request');
const app = getApp();

Page({
  data: {
    userInfo: null,
    stats: {
      total: 0,
      mastered: 0,
      halfMastered: 0,
      notMastered: 0
    },
    recentMistakes: [],
    loading: true
  },

  onLoad() {
    if (!app.checkLogin()) return;
    this.loadDashboard();
  },

  onShow() {
    if (app.getToken()) {
      this.loadDashboard();
    }
  },

  async loadDashboard() {
    this.setData({ loading: true });
    
    try {
      // 获取用户信息
      const userInfo = app.globalData.userInfo;
      this.setData({ userInfo });

      // 统计走后端聚合接口，最近错题只拉第一页 5 条
      const [statsRes, listRes] = await Promise.all([
        get('/api/mistakes/stats'),
        get('/api/mistakes', { page: 1, size: 5 })
      ]);

      const stats = {
        total: statsRes.data.total || 0,
        mastered: statsRes.data.mastered || 0,
        halfMastered: statsRes.data.halfMastered || 0,
        notMastered: statsRes.data.notMastered || 0
      };

      const recentMistakes = listRes.data.content || [];

      this.setData({
        stats,
        recentMistakes,
        loading: false
      });
    } catch (err) {
      console.error('加载首页失败', err);
      this.setData({ loading: false });
    }
  },

  goMistakeList() {
    wx.switchTab({ url: '/pages/mistake-list/mistake-list' });
  },

  goAddMistake() {
    wx.switchTab({ url: '/pages/mistake-form/mistake-form' });
  },

  goKnowledgeSummary() {
    wx.navigateTo({ url: '/pages/knowledge-summary/knowledge-summary' });
  },

  goDetail(e) {
    const id = e.currentTarget.dataset.id;
    wx.navigateTo({ url: `/pages/mistake-detail/mistake-detail?id=${id}` });
  },

  handleLogout() {
    wx.showModal({
      title: '确认退出',
      content: '确定要退出登录吗？',
      success(res) {
        if (res.confirm) {
          app.logout();
        }
      }
    });
  },

  getSubjectName(subject) {
    const map = {
      'MATH': '数学', 'PHYSICS': '物理', 'CHEMISTRY': '化学',
      'BIOLOGY': '生物', 'ENGLISH': '英语', 'CHINESE': '语文'
    };
    return map[subject] || subject;
  },

  getStatusName(status) {
    const map = { 0: '未掌握', 1: '半掌握', 2: '已掌握' };
    return map[status] || '未知';
  },

  formatTime(time) {
    if (!time) return '';
    const date = new Date(time);
    return `${date.getMonth() + 1}/${date.getDate()}`;
  }
});
