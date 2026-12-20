// pages/knowledge-viewer/knowledge-viewer.js
Page({
  data: {
    url: ''
  },

  onLoad(options) {
    let url = '';
    let title = '知识总结';
    try {
      url = options.url ? decodeURIComponent(options.url) : '';
      title = options.title ? decodeURIComponent(options.title) : title;
    } catch (e) {
      url = '';
    }
    wx.setNavigationBarTitle({ title });
    if (!/^https?:\/\//.test(url)) {
      wx.showToast({ title: '页面地址无效', icon: 'none' });
      return;
    }
    this.setData({ url });
  }
});
