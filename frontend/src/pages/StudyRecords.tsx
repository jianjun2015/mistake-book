import React, { useEffect, useState } from 'react';
import {
  Card, Table, Tag, Button, Space, Statistic, Row, Col, Empty, Popconfirm, message, Spin,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { ReloadOutlined, DeleteOutlined, TrophyOutlined } from '@ant-design/icons';
import { useNavigate } from 'react-router-dom';
import MainLayout from '../components/layout/MainLayout';
import { getStudyRecords, getStudyRecordSummary, deleteStudyRecord } from '../api/studyRecord';
import type { StudyRecord, StudyRecordSummary } from '../api/studyRecord';

const MODULE_LABEL: Record<string, { label: string; color: string }> = {
  phonetic: { label: '音标练习', color: 'blue' },
  math: { label: '数学专项', color: 'green' },
  exam: { label: '试卷生成', color: 'purple' },
  thinking: { label: '思维题', color: 'orange' },
  kb: { label: '知识检索', color: 'cyan' },
  kb_chat: { label: '知识问答', color: 'geekblue' },
};

const StudyRecordsPage: React.FC = () => {
  const navigate = useNavigate();
  const [loading, setLoading] = useState(true);
  const [records, setRecords] = useState<StudyRecord[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [summary, setSummary] = useState<StudyRecordSummary>({ totalCount: 0, modules: [] });

  const fetchAll = async (p = page) => {
    setLoading(true);
    try {
      const res = await getStudyRecords(p, 20);
      setRecords(res.data.content);
      setTotal(res.data.totalElements);
      const s = await getStudyRecordSummary();
      setSummary(s.data);
    } catch (e) {
      console.error('获取学习记录失败', e);
      message.error('获取学习记录失败');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchAll(page);
  }, [page]);

  const handleDelete = async (id: number) => {
    try {
      await deleteStudyRecord(id);
      message.success('删除成功');
      fetchAll(page);
    } catch {
      message.error('删除失败');
    }
  };

  const columns: ColumnsType<StudyRecord> = [
    {
      title: '模块',
      dataIndex: 'module',
      width: 120,
      render: (m: string) => (
        <Tag color={MODULE_LABEL[m]?.color || 'default'}>{MODULE_LABEL[m]?.label || m}</Tag>
      ),
    },
    { title: '场景', dataIndex: 'scene', width: 120, render: (v: string) => v || '-' },
    {
      title: '成绩',
      key: 'score',
      width: 140,
      render: (_, r) => (
        <span>
          {r.correctCount != null && r.totalCount ? `${r.correctCount}/${r.totalCount}` : '-'}
          {r.score != null && (
            <>
              <span style={{ color: '#bfbfbf', margin: '0 6px' }}>·</span>
              <span style={{ color: '#1890ff' }}>{r.score} 分</span>
            </>
          )}
        </span>
      ),
    },
    { title: '说明', dataIndex: 'detail', render: (v: string) => v || '-' },
    {
      title: '时间',
      dataIndex: 'createTime',
      width: 170,
      render: (v: string) => (v ? new Date(v).toLocaleString('zh-CN') : '-'),
    },
    {
      title: '操作',
      key: 'action',
      width: 90,
      render: (_, r) => (
        <Popconfirm title="确定删除这条记录？" onConfirm={() => handleDelete(r.id)}>
          <Button type="link" danger size="small" icon={<DeleteOutlined />}>删除</Button>
        </Popconfirm>
      ),
    },
  ];

  return (
    <MainLayout>
      <div style={{ padding: 24 }}>
        <h2 style={{ marginBottom: 8 }}>📈 学习记录</h2>
        <div style={{ color: '#999', marginBottom: 24 }}>
          记录每次练习的成绩，让学习过程有迹可循
        </div>

        <Row gutter={[16, 16]} style={{ marginBottom: 24 }}>
          <Col xs={12} sm={6}>
            <Card>
              <Statistic title="累计练习" value={summary.totalCount} suffix="次" />
            </Card>
          </Col>
          {summary.modules.map((m) => (
            <Col xs={12} sm={6} key={m.module}>
              <Card>
                {m.avgScore == null ? (
                  // 该模块不记分数（如试卷生成、知识检索/问答、记录数），只展示次数
                  <Statistic
                    title={MODULE_LABEL[m.module]?.label || m.module}
                    value={m.count}
                    suffix="次"
                    prefix={<TrophyOutlined />}
                  />
                ) : (
                  <Statistic
                    title={MODULE_LABEL[m.module]?.label || m.module}
                    value={m.avgScore}
                    suffix="分"
                    prefix={<TrophyOutlined />}
                    valueStyle={{ color: '#52c41a' }}
                  />
                )}
                <div style={{ color: '#999', fontSize: 12 }}>
                  {m.avgScore == null ? '平均分不适用' : `共 ${m.count} 次练习`}
                </div>
              </Card>
            </Col>
          ))}
        </Row>

        <Card
          title="练习明细"
          extra={
            <Space>
              <Button icon={<ReloadOutlined />} onClick={() => fetchAll(page)}>刷新</Button>
              <Button type="primary" onClick={() => navigate('/phonetic-practice')}>去音标练习</Button>
            </Space>
          }
        >
          {loading ? (
            <Spin tip="加载中..." />
          ) : records.length === 0 ? (
            <Empty description="还没有练习记录，去做一次音标练习试试吧" />
          ) : (
            <Table
              rowKey="id"
              columns={columns}
              dataSource={records}
              pagination={{
                current: page,
                pageSize: 20,
                total,
                onChange: (p) => setPage(p),
                showTotal: (t) => `共 ${t} 条`,
              }}
            />
          )}
        </Card>
      </div>
    </MainLayout>
  );
};

export default StudyRecordsPage;
