import { MemoryRouter } from 'react-router-dom';
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { LandingPage } from '../LandingPage';

describe('LandingPage', () => {
  it('renders public hero, navigation links, connected systems, and lifecycle stages', () => {
    const { container } = render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>,
    );

    expect(
      screen.getByRole('heading', {
        name: /Access follows the employee, from the first day to the last\./i,
      }),
    ).toBeInTheDocument();

    expect(screen.getAllByRole('link', { name: /Sign in/i })[0]).toHaveAttribute('href', '/login');
    expect(screen.getAllByRole('link', { name: /Open the console/i })[0]).toHaveAttribute(
      'href',
      '/dashboard',
    );
    expect(screen.getByRole('link', { name: /See how it works/i })).toHaveAttribute(
      'href',
      '#lifecycle',
    );
    expect(container.querySelector('a button')).toBeNull();
    expect(screen.getAllByText('GitHub').length).toBeGreaterThanOrEqual(1);
    expect(screen.getAllByText('Discord').length).toBeGreaterThanOrEqual(1);
    expect(screen.getAllByText('Email').length).toBeGreaterThanOrEqual(1);
    expect(screen.getAllByText('Slack').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByRole('heading', { name: 'Joiner' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Mover' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Leaver' })).toBeInTheDocument();
  });
});
