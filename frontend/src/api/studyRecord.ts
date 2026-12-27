import request from '../utils/request';
import type { ApiResponse } from '../types';

export interface StudyRecord {
  id: number;
  userId: number;
  module: string;
  scene?: string;
  totalCount?: number;
  correctCount?: number;
  score?: number;
  durationSeconds?: number;
  detail?: string;
  createTime: string;
}

export interface StudyRecordSummary {
  totalCount: number;
  modules: { module: string; count: number; avgScore: number | null }[];
}

// 记录一次练习结果
export const createStudyRecord = (data: {
  module: string;
  scene?: string;
  totalCount?: number;
  correctCount?: number;
  score?: number;
  durationSeconds?: number;
  detail?: string;
}) => request.post<any, ApiResponse<StudyRecord>>('/study-records', data);

// 分页获取学习记录
export const getStudyRecords = (page = 1, size = 20) =>
  request.get<any, ApiResponse<{ content: StudyRecord[]; totalElements: number; totalPages: number }>>(
    '/study-records',
    { params: { page, size } },
  );

// 学习记录统计
export const getStudyRecordSummary = () =>
  request.get<any, ApiResponse<StudyRecordSummary>>('/study-records/summary');

// 删除学习记录
export const deleteStudyRecord = (id: number) =>
  request.delete<any, ApiResponse<void>>(`/study-records/${id}`);
