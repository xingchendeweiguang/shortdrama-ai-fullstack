import React, { useEffect, useState } from 'react';
import {
  Alert,
  Button,
  Card,
  Col,
  Input,
  Popconfirm,
  Row,
  Select,
  Space,
  Statistic,
  Table,
  Tag,
  message,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import {
  AppRefundTicket,
  AppUser,
  RefundTicketQueryParams,
  approveRefundTicketApi,
  getRefundTicketListApi,
  getUserListApi,
  rejectRefundTicketApi,
} from './api';

const EMPTY_FILTERS: RefundTicketQueryParams = {
  userId: undefined,
  orderNo: '',
  ticketNo: '',
  status: undefined,
  reviewer: '',
};

export default function RefundTickets() {
  const [tickets, setTickets] = useState<AppRefundTicket[]>([]);
  const [users, setUsers] = useState<AppUser[]>([]);
  const [filters, setFilters] = useState<RefundTicketQueryParams>(EMPTY_FILTERS);
  const [loading, setLoading] = useState(false);
  const [actingId, setActingId] = useState<number | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const userMap = users.reduce<Record<number, AppUser>>((acc, u) => {
    acc[u.id] = u;
    return acc;
  }, {});

  const loadTickets = async (queryParams: RefundTicketQueryParams = filters) => {
    setLoading(true);
    setErrorMsg(null);
    try {
      const { result, httpStatus } = await getRefundTicketListApi(queryParams);
      if (httpStatus === 200 && result.code === 200) {
        setTickets(result.data || []);
      } else {
        setTickets([]);
        setErrorMsg(result.message || `加载工单失败 (${httpStatus})，请先完成后端 /refund-tickets 接口`);
      }
    } catch {
      setErrorMsg('无法连接后端 http://localhost:8080，请确认后端已启动');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadTickets(EMPTY_FILTERS);
    getUserListApi()
      .then(({ result, httpStatus }) => {
        if (httpStatus === 200 && result.code === 200) {
          setUsers(result.data || []);
        }
      })
      .catch(() => {
        // 用户列表加载失败不阻塞工单审批主流程
      });
  }, []);

  const handleSearch = () => {
    loadTickets(filters);
  };

  const handleReset = () => {
    setFilters(EMPTY_FILTERS);
    loadTickets(EMPTY_FILTERS);
  };

  const handleApprove = async (record: AppRefundTicket) => {
    setActingId(record.id);
    try {
      const { result, httpStatus } = await approveRefundTicketApi(record.id);
      if (httpStatus === 200 && result.code === 200) {
        message.success(`工单 ${record.ticketNo} 已审批通过并完成退款！`);
        await loadTickets(filters);
      } else {
        message.error(result.message || `审批失败 (${httpStatus})`);
      }
    } catch {
      message.error('审批请求失败');
    } finally {
      setActingId(null);
    }
  };

  const handleReject = async (record: AppRefundTicket) => {
    setActingId(record.id);
    try {
      const { result, httpStatus } = await rejectRefundTicketApi(record.id);
      if (httpStatus === 200 && result.code === 200) {
        message.info(`工单 ${record.ticketNo} 已驳回`);
        await loadTickets(filters);
      } else {
        message.error(result.message || `驳回失败 (${httpStatus})`);
      }
    } catch {
      message.error('驳回请求失败');
    } finally {
      setActingId(null);
    }
  };

  const pendingCount = tickets.filter((t) => t.status === 'PENDING').length;
  const riskCount = tickets.filter((t) => t.status === 'PENDING' && t.needRiskReview).length;
  const approvedCount = tickets.filter((t) => t.status === 'APPROVED').length;
  const rejectedCount = tickets.filter((t) => t.status === 'REJECTED').length;

  const columns: ColumnsType<AppRefundTicket> = [
    {
      title: '工单号',
      dataIndex: 'ticketNo',
      key: 'ticketNo',
      width: 170,
      render: (val: string) => <strong style={{ whiteSpace: 'nowrap' }}>{val}</strong>,
    },
    {
      title: '关联订单号',
      dataIndex: 'orderNo',
      key: 'orderNo',
      width: 170,
      render: (val: string) => <span style={{ whiteSpace: 'nowrap' }}>{val}</span>,
    },
    {
      title: '用户',
      dataIndex: 'userId',
      key: 'userId',
      width: 120,
      render: (val: number) => {
        const user = userMap[val];
        return <span style={{ whiteSpace: 'nowrap' }}>{user ? `#${val} (${user.username})` : `#${val}`}</span>;
      },
    },
    {
      title: '退款金额',
      key: 'amount',
      width: 165,
      render: (_, record) => (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 4, alignItems: 'flex-start' }}>
          <strong style={{ whiteSpace: 'nowrap' }}>
            {record.orderAmount} {record.currency}
          </strong>
          {record.needRiskReview && (
            <Tag color="error" style={{ marginInlineEnd: 0 }}>
              超50$ · 需风控复核
            </Tag>
          )}
        </div>
      ),
    },
    {
      title: '申请原因',
      dataIndex: 'reason',
      key: 'reason',
      minWidth: 180,
      ellipsis: true,
    },
    {
      title: '状态',
      dataIndex: 'status',
      key: 'status',
      width: 130,
      render: (status: AppRefundTicket['status']) => {
        if (status === 'PENDING') return <Tag color="processing">待管理员审批</Tag>;
        if (status === 'APPROVED') return <Tag color="success">已同意并退款</Tag>;
        return <Tag color="default">已驳回</Tag>;
      },
    },
    {
      title: '审批人',
      dataIndex: 'reviewer',
      key: 'reviewer',
      width: 100,
      render: (val?: string) => val || '-',
    },
    {
      title: '创建时间',
      dataIndex: 'createdAt',
      key: 'createdAt',
      width: 168,
      render: (val?: string) => (
        <span style={{ fontSize: 12, color: '#64748b', whiteSpace: 'nowrap' }}>{val || '-'}</span>
      ),
    },
    {
      title: '操作（仅 ADMIN）',
      key: 'actions',
      width: 165,
      fixed: 'right',
      render: (_, record) =>
        record.status === 'PENDING' ? (
          <Space size={6}>
            <Popconfirm
              title={`确认同意工单 ${record.ticketNo}？`}
              description="将触发真实退款事务（InnoDB 行锁防重 + 扣减金币/取消会员）"
              okText="确认退款"
              cancelText="取消"
              onConfirm={() => handleApprove(record)}
            >
              <Button
                type="primary"
                size="small"
                loading={actingId === record.id}
              >
                同意并退款
              </Button>
            </Popconfirm>
            <Popconfirm
              title={`确认驳回工单 ${record.ticketNo}？`}
              okText="确认驳回"
              cancelText="取消"
              onConfirm={() => handleReject(record)}
            >
              <Button
                danger
                size="small"
                loading={actingId === record.id}
              >
                驳回
              </Button>
            </Popconfirm>
          </Space>
        ) : (
          <span style={{ color: '#94a3b8', fontSize: 12 }}>已办结</span>
        ),
    },
  ];

  return (
    <div style={{ width: '100%' }}>
      <Row gutter={16} style={{ marginBottom: 16 }}>
        <Col span={6}>
          <Card size="small">
            <Statistic title="待人工审批（PENDING）" value={pendingCount} valueStyle={{ color: '#1677ff' }} />
          </Card>
        </Col>
        <Col span={6}>
          <Card size="small">
            <Statistic title="其中需风控复核（>50$）" value={riskCount} valueStyle={{ color: '#cf1322' }} />
          </Card>
        </Col>
        <Col span={6}>
          <Card size="small">
            <Statistic title="已同意并退款" value={approvedCount} valueStyle={{ color: '#3f8600' }} />
          </Card>
        </Col>
        <Col span={6}>
          <Card size="small">
            <Statistic title="已驳回" value={rejectedCount} valueStyle={{ color: '#64748b' }} />
          </Card>
        </Col>
      </Row>

      <Card
        title={
          <Space>
            <span>退款工单审批中心</span>
            <Tag color="purple">HITL 人机协同闭环</Tag>
            <Tag color="blue">AI 建单 → ADMIN 审批 → 幂等退款</Tag>
          </Space>
        }
        extra={
          <Button onClick={() => loadTickets(filters)} loading={loading}>
            刷新工单
          </Button>
        }
      >
        <div
          style={{
            marginBottom: 16,
            padding: 12,
            background: '#f8fafc',
            borderRadius: 8,
            border: '1px solid #e2e8f0',
          }}
        >
          <Row gutter={[12, 12]} align="middle">
            <Col xs={24} sm={12} md={4}>
              <Select
                allowClear
                showSearch
                optionFilterProp="label"
                placeholder="筛选用户"
                style={{ width: '100%' }}
                value={filters.userId}
                onChange={(val) => setFilters((prev) => ({ ...prev, userId: val }))}
                options={users.map((u) => ({
                  value: u.id,
                  label: `#${u.id} ${u.username}`,
                }))}
              />
            </Col>
            <Col xs={24} sm={12} md={4}>
              <Input
                allowClear
                placeholder="订单号（如 ORD...）"
                value={filters.orderNo}
                onChange={(e) => setFilters((prev) => ({ ...prev, orderNo: e.target.value }))}
                onPressEnter={handleSearch}
              />
            </Col>
            <Col xs={24} sm={12} md={4}>
              <Input
                allowClear
                placeholder="工单号（如 TK...）"
                value={filters.ticketNo}
                onChange={(e) => setFilters((prev) => ({ ...prev, ticketNo: e.target.value }))}
                onPressEnter={handleSearch}
              />
            </Col>
            <Col xs={24} sm={12} md={4}>
              <Select
                allowClear
                placeholder="审批状态"
                style={{ width: '100%' }}
                value={filters.status}
                onChange={(val) => setFilters((prev) => ({ ...prev, status: val }))}
                options={[
                  { value: 'PENDING', label: '待管理员审批 (PENDING)' },
                  { value: 'APPROVED', label: '已同意并退款 (APPROVED)' },
                  { value: 'REJECTED', label: '已驳回 (REJECTED)' },
                ]}
              />
            </Col>
            <Col xs={24} sm={12} md={4}>
              <Input
                allowClear
                placeholder="审批人（如 admin）"
                value={filters.reviewer}
                onChange={(e) => setFilters((prev) => ({ ...prev, reviewer: e.target.value }))}
                onPressEnter={handleSearch}
              />
            </Col>
            <Col xs={24} sm={12} md={4}>
              <Space>
                <Button type="primary" onClick={handleSearch} loading={loading}>
                  查询
                </Button>
                <Button onClick={handleReset} disabled={loading}>
                  重置
                </Button>
              </Space>
            </Col>
          </Row>
        </div>

        {errorMsg && (
          <Alert
            type="warning"
            showIcon
            message={errorMsg}
            style={{ marginBottom: 14 }}
          />
        )}
        <Table
          rowKey="id"
          columns={columns}
          dataSource={tickets}
          loading={loading}
          scroll={{ x: 'max-content' }}
          pagination={{ pageSize: 10 }}
          locale={{ emptyText: '暂无退款审批工单（可在 AI 客服 Agent 聊天框发起退款申请自动生成）' }}
        />
      </Card>
    </div>
  );
}
