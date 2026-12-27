import React, { useState } from 'react';
import { Input } from 'antd';
import { SearchOutlined } from '@ant-design/icons';

interface SearchBarProps {
  onSearch: (keyword: string) => void;
  placeholder?: string;
}

/**
 * 搜索框（单一受控输入）
 * 修复：原实现同时渲染 Input + Input.Search，各自维护值，
 * 在右侧 Input.Search 中输入时外部 keyword 不更新 → 点「搜索」无反应。
 */
const SearchBar: React.FC<SearchBarProps> = ({ onSearch, placeholder = '搜索错题内容...' }) => {
  const [keyword, setKeyword] = useState('');

  const handleSearch = (value?: string) => {
    const kw = (value ?? keyword).trim();
    if (kw) onSearch(kw);
  };

  return (
    <Input.Search
      placeholder={placeholder}
      value={keyword}
      onChange={(e) => setKeyword(e.target.value)}
      onSearch={handleSearch}
      enterButton="搜索"
      allowClear
      prefix={<SearchOutlined />}
      style={{ maxWidth: 500 }}
    />
  );
};

export default SearchBar;
