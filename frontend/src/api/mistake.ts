import request from '../utils/request';
import type { Mistake, MistakeForm, ApiResponse, PageResponse } from '../types';

// 获取错题列表
export const getMistakeList = (page: number = 1, size: number = 10) => {
  return request.get<any, ApiResponse<PageResponse<Mistake>>>('/mistakes', {
    params: { page, size },
  });
};

// 错题统计（全量，用于首页仪表盘）
export const getMistakeStatistics = () => {
  return request.get<any, ApiResponse<{ total: number; unmastered: number; halfMastered: number; mastered: number }>>('/mistakes/statistics');
};

// 获取错题详情
export const getMistake = (id: number) => {
  return request.get<any, ApiResponse<Mistake>>(`/mistakes/${id}`);
};

// 创建错题
export const createMistake = (data: MistakeForm) => {
  return request.post<any, ApiResponse<Mistake>>('/mistakes', data);
};

// 更新错题
export const updateMistake = (id: number, data: MistakeForm) => {
  return request.put<any, ApiResponse<Mistake>>(`/mistakes/${id}`, data);
};

// 删除错题
export const deleteMistake = (id: number) => {
  return request.delete<any, ApiResponse<null>>(`/mistakes/${id}`);
};

// 更新掌握状态
export const updateMistakeStatus = (id: number, status: number) => {
  return request.put<any, ApiResponse<Mistake>>(`/mistakes/${id}/status`, null, {
    params: { status },
  });
};

// 搜索错题
export const searchMistakes = (keyword: string, page: number = 1, size: number = 10) => {
  return request.get<any, ApiResponse<PageResponse<Mistake>>>('/mistakes/search', {
    params: { keyword, page, size },
  });
};

// 按学科筛选
export const getMistakesBySubject = (subject: string, page: number = 1, size: number = 10) => {
  return request.get<any, ApiResponse<PageResponse<Mistake>>>(`/mistakes/subject/${subject}`, {
    params: { page, size },
  });
};

// 获取学科列表
export const getSubjects = () => {
  return request.get<any, ApiResponse<string[]>>('/mistakes/subjects');
};

// 今日待复习列表（艾宾浩斯）
export const getTodayReview = () => {
  return request.get<any, ApiResponse<Mistake[]>>('/mistakes/review/today');
};

// 完成一次复习（下次复习时间按艾宾浩斯曲线顺延）
export const reviewMistake = (id: number) => {
  return request.put<any, ApiResponse<Mistake>>(`/mistakes/${id}/review`);
};
