// pages/knowledge-summary/knowledge-summary.js
const app = getApp();

Page({
  data: {
    gradeOptions: [
      { key: 'grade1', name: '一年级' },
      { key: 'grade2', name: '二年级' },
      { key: 'grade3', name: '三年级' },
      { key: 'grade4', name: '四年级' },
      { key: 'grade5', name: '五年级' }
    ],
    semesterOptions: [
      { key: 'up', name: '上学期' },
      { key: 'down', name: '下学期' }
    ],
    subjectOptions: [
      { key: 'chinese', name: '语文', icon: '📖', color: '#eb2f96' },
      { key: 'math', name: '数学', icon: '🔢', color: '#ff4d4f' },
      { key: 'english', name: '英语', icon: '🔤', color: '#faad14' }
    ],
    gradeIndex: 2,
    semesterIndex: 0
  },

  onLoad() {
    if (!app.checkLogin()) return;
  },

  onGradeChange(e) {
    this.setData({ gradeIndex: Number(e.detail.value) });
  },

  onSemesterChange(e) {
    this.setData({ semesterIndex: Number(e.detail.value) });
  },

  openSubject(e) {
    const subject = e.currentTarget.dataset.subject;
    const grade = this.data.gradeOptions[this.data.gradeIndex];
    const semester = this.data.semesterOptions[this.data.semesterIndex];
    const semesterKey = `${grade.key}-${semester.key}`;
    const baseUrl = app.globalData.baseUrl;
    const url = `${baseUrl}/knowledge/${semesterKey}/${subject.key}.html`;
    const title = `${subject.name} · ${grade.name}${semester.name}`;
    wx.navigateTo({
      url: `/pages/knowledge-viewer/knowledge-viewer?url=${encodeURIComponent(url)}&title=${encodeURIComponent(title)}`
    });
  }
});
