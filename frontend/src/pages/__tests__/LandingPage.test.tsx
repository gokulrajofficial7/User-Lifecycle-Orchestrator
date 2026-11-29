import { MemoryRouter } from 'react-router-dom';
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { LandingPage } from '../LandingPage';

describe('LandingPage', () => {
  it('renders public hero, navigation links, connected systems, and lifecycle stages', () => {
    render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>,
    );

    expect(
      screen.getByRole('heading', {
        name: /Access follows the employee, from the first day to the last\./i,
      }),
    ).toBeInTheDocument();

    expect(screen.getByRole('link', { name: /Sign in/i })).toHaveAttribute('href', '/login');
    expect(screen.getByRole('link', { name: /Open the console/i })).toHaveAttribute(
      'href',
      '/dashboard',
    );
    expect(screen.getByText('GitHub')).toBeInTheDocument();
    expect(screen.getByText('Discord')).toBeInTheDocument();
    expect(screen.getByText('Email')).toBeInTheDocument();
    expect(screen.getByText('Slack')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Joiner' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Mover' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Leaver' })).toBeInTheDocument();
  });
});
