import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Card, Button, Space, Tag, Empty, Spin, message, Statistic, Row, Col, Alert } from 'antd';
import {
  ReloadOutlined,
  CheckOutlined,
  EyeOutlined,
  ThunderboltOutlined,
} from '@ant-design/icons';
import MainLayout from '../components/layout/MainLayout';
import { getTodayReview, reviewMistake } from '../api/mistake';
import { SUBJECT_MAP, STATUS_MAP } from '../types';
import type { Mistake } from '../types';

/**
 * 今日复习（艾宾浩斯遗忘曲线）
 * 间隔：1 → 2 → 4 → 7 → 15 → 30 天
 */
const ReviewToday: React.FC = () => {
  const navigate = useNavigate();
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState<number | null>(null);
  const [list, setList] = useState<Mistake[]>([]);
  const [index, setIndex] = useState(0);
  const [showAnswer, setShowAnswer] = useState(false);
  // 本次会话已复习数量（提交成功后 +1）
  const [reviewedCount, setReviewedCount] = useState(0);

  const fetchData = async () => {
    setLoading(true);
    try {
      const res = await getTodayReview();
      setList(res.data);
      setIndex(0);
      setShowAnswer(false);
      setReviewedCount(0);
    } catch (error) {
      console.error('获取今日复习失败', error);
      message.error('获取今日复习失败');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchData();
  }, []);

  const handleReview = async (id: number) => {
    setSubmitting(id);
    try {
      const res = await reviewMistake(id);
      const next = res.data.nextReviewTime;
      message.success(next ? `复习完成，下次复习：${new Date(next).toLocaleDateString('zh-CN')}` : '复习完成，已连续复习 7 次！');
      setList((prev) => prev.filter((m) => m.id !== id));
      setReviewedCount((c) => c + 1);
      setShowAnswer(false);
      setIndex(0);
    } catch {
      message.error('提交复习失败');
    } finally {
      setSubmitting(null);
    }
  };

  const current = list[index];

  return (
    <MainLayout>
      <div style={{ padding: 24 }}>
        <h2 style={{ marginBottom: 8 }}>🔁 今日复习</h2>
        <div style={{ color: '#999', marginBottom: 24 }}>
          按艾宾浩斯遗忘曲线安排：1 → 2 → 4 → 7 → 15 → 30 天
        </div>

        <Row gutter={[16, 16]} style={{ marginBottom: 24 }}>
          <Col xs={12} sm={8}>
            <Card>
              <Statistic title="待复习" value={list.length} suffix="题" valueStyle={{ color: '#faad14' }} />
            </Card>
          </Col>
          <Col xs={12} sm={8}>
            <Card>
              <Statistic
                title="本次已复习"
                value={reviewedCount}
                suffix="题"
                valueStyle={{ color: '#52c41a' }}
              />
            </Card>
          </Col>
          <Col xs={24} sm={8}>
            <Card>
              <Button onClick={fetchData} icon={<ReloadOutlined />} block>
                刷新
              </Button>
            </Card>
          </Col>
        </Row>

        {loading ? (
          <Spin tip="加载中..." />
        ) : list.length === 0 ? (
          <Card>
            <Empty description="今天没有需要复习的错题">
              <Button type="primary" onClick={() => navigate('/mistakes')}>
                去错题列表
              </Button>
            </Empty>
          </Card>
        ) : (
          <Card
            title={
              <Space>
                <Tag color="orange">第 {index + 1} / {list.length} 题</Tag>
                {current.subject && (
                  <Tag color={SUBJECT_MAP[current.subject]?.color}>{SUBJECT_MAP[current.subject]?.name || current.subject}</Tag>
                )}
                <Tag color={STATUS_MAP[current.status as 0 | 1 | 2]?.color as any}>
                  {STATUS_MAP[current.status as 0 | 1 | 2]?.label}
                </Tag>
              </Space>
            }
            extra={
              <Button
                icon={<EyeOutlined />}
                onClick={() => {
                  let i = index + 1;
                  if (i >= list.length) i = 0;
                  setIndex(i);
                  setShowAnswer(false);
                }}
              >
                下一题
              </Button>
            }
          >
            <div style={{ fontSize: 16, fontWeight: 500, marginBottom: 16 }}>
              {current.title || '（无标题）'}
            </div>
            <div style={{ whiteSpace: 'pre-wrap', marginBottom: 16 }}>{current.content}</div>

            {!showAnswer ? (
              <Button type="primary" onClick={() => setShowAnswer(true)} icon={<ThunderboltOutlined />}>
                显示答案
              </Button>
            ) : (
              <Alert
                type="success"
                message="参考答案"
                description={<div style={{ whiteSpace: 'pre-wrap' }}>{current.correctAnswer || '（未填写）'}</div>}
                style={{ marginBottom: 16 }}
              />
            )}

            {showAnswer && current.wrongReason && (
              <Alert
                type="warning"
                message="错因"
                description={<div style={{ whiteSpace: 'pre-wrap' }}>{current.wrongReason}</div>}
                style={{ marginBottom: 16 }}
              />
            )}

            <div style={{ marginTop: 24, display: 'flex', gap: 12, flexWrap: 'wrap' }}>
              <Button
                type="primary"
                icon={<CheckOutlined />}
                loading={submitting === current.id}
                onClick={() => handleReview(current.id)}
              >
                我记住了（下次再练）
              </Button>
              <Button onClick={() => navigate(`/mistakes/${current.id}`)}>查看详情</Button>
            </div>
          </Card>
        )}
      </div>
    </MainLayout>
  );
};

export default ReviewToday;
