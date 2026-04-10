import { Link, Route, Routes } from 'react-router-dom';
import { DashboardPage } from '../pages/DashboardPage';

export function App() {
  return (
    <div style={{ fontFamily: 'Arial, sans-serif', padding: 24 }}>
      <header style={{ marginBottom: 24 }}>
        <h1>Grafana Reporter</h1>
        <nav>
          <Link to="/">Dashboard</Link>
        </nav>
      </header>
      <Routes>
        <Route path="/" element={<DashboardPage />} />
      </Routes>
    </div>
  );
}
