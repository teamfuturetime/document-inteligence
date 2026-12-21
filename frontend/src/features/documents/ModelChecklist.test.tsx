import { fireEvent, render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { ModelChecklist, formatRunSource } from './ModelChecklist';

const MODELS = ['gemini-3.5-flash-lite', 'gemini-3.6-flash', 'gemma-4-31b-it'];

describe('ModelChecklist', () => {
  it('renders nothing when models list is empty', () => {
    const { container } = render(
      <ModelChecklist models={[]} defaultModel={null} value={null} onChange={vi.fn()} />,
    );
    expect(container).toBeEmptyDOMElement();
  });

  it('opens the checklist with auto default/fallback hint and allowlisted models', () => {
    render(
      <ModelChecklist
        models={MODELS}
        defaultModel="gemini-3.5-flash-lite"
        fallbackModel="gemma-4-31b-it"
        value={null}
        onChange={vi.fn()}
      />,
    );

    const trigger = screen.getByRole('button', { name: 'Model: Tự động (auto)' });
    expect(trigger).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument();

    fireEvent.click(trigger);
    expect(trigger).toHaveAttribute('aria-expanded', 'true');

    const group = screen.getByRole('radiogroup', { name: 'Chọn model xử lý' });
    expect(within(group).getByText('Tự động (auto)')).toBeVisible();
    expect(
      within(group).getByText('gemini-3.5-flash-lite · dự phòng gemma-4-31b-it'),
    ).toBeVisible();
    for (const model of MODELS) {
      expect(within(group).getByText(model)).toBeVisible();
    }
    expect(within(group).getAllByText('Không dự phòng')).toHaveLength(MODELS.length);
    expect(within(group).getByRole('radio', { name: /Tự động \(auto\)/ })).toBeChecked();
  });

  it('shows default-only hint when fallback is missing or matches default', () => {
    render(
      <ModelChecklist
        models={MODELS}
        defaultModel="gemini-3.5-flash-lite"
        fallbackModel="gemini-3.5-flash-lite"
        value={null}
        onChange={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Model: Tự động (auto)' }));
    expect(screen.getByText('gemini-3.5-flash-lite · mặc định')).toBeVisible();
  });

  it('selects an explicit model and switches back to auto', () => {
    const onChange = vi.fn();
    const { rerender } = render(
      <ModelChecklist
        models={MODELS}
        defaultModel="gemini-3.5-flash-lite"
        fallbackModel="gemma-4-31b-it"
        value={null}
        onChange={onChange}
      />,
    );

    const trigger = screen.getByRole('button', { name: 'Model: Tự động (auto)' });
    fireEvent.click(trigger);
    fireEvent.click(screen.getByRole('radio', { name: /gemini-3\.6-flash/ }));

    expect(onChange).toHaveBeenCalledWith('gemini-3.6-flash');
    expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument();
    expect(trigger).toHaveFocus();

    rerender(
      <ModelChecklist
        models={MODELS}
        defaultModel="gemini-3.5-flash-lite"
        fallbackModel="gemma-4-31b-it"
        value="gemini-3.6-flash"
        onChange={onChange}
      />,
    );

    const updatedTrigger = screen.getByRole('button', { name: 'Model: gemini-3.6-flash' });
    fireEvent.click(updatedTrigger);
    expect(screen.getByRole('radio', { name: /gemini-3\.6-flash/ })).toBeChecked();
    fireEvent.click(screen.getByRole('radio', { name: /Tự động \(auto\)/ }));

    expect(onChange).toHaveBeenLastCalledWith(null);
    expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument();
    expect(updatedTrigger).toHaveFocus();
  });

  it('closes on Escape, outside mousedown, and when disabled becomes true', () => {
    const { rerender } = render(
      <div>
        <ModelChecklist
          models={MODELS}
          defaultModel="gemini-3.5-flash-lite"
          value={null}
          onChange={vi.fn()}
        />
        <button type="button">Outside</button>
      </div>,
    );

    const trigger = screen.getByRole('button', { name: 'Model: Tự động (auto)' });

    fireEvent.click(trigger);
    expect(screen.getByRole('radiogroup')).toBeVisible();
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument();
    expect(trigger).toHaveFocus();

    fireEvent.click(trigger);
    expect(screen.getByRole('radiogroup')).toBeVisible();
    fireEvent.mouseDown(screen.getByRole('button', { name: 'Outside' }));
    expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument();

    fireEvent.click(trigger);
    expect(screen.getByRole('radiogroup')).toBeVisible();
    rerender(
      <div>
        <ModelChecklist
          models={MODELS}
          defaultModel="gemini-3.5-flash-lite"
          value={null}
          disabled
          onChange={vi.fn()}
        />
        <button type="button">Outside</button>
      </div>,
    );
    expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument();
    expect(trigger).toBeDisabled();
    expect(trigger).toHaveAttribute('aria-expanded', 'false');

    rerender(
      <div>
        <ModelChecklist
          models={MODELS}
          defaultModel="gemini-3.5-flash-lite"
          value={null}
          disabled={false}
          onChange={vi.fn()}
        />
        <button type="button">Outside</button>
      </div>,
    );
    expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument();
  });
});

describe('formatRunSource', () => {
  it('formats local, server, explicit model, and fallback metadata', () => {
    expect(formatRunSource(null)).toBe('Local');
    expect(formatRunSource({ provider: 'tesseract' })).toBe('Local');
    expect(formatRunSource({ provider: 'gemini' })).toBe('Server');
    expect(formatRunSource({ provider: 'gemini', model: 'gemini-3.6-flash' })).toBe(
      'Server · gemini-3.6-flash',
    );
    expect(
      formatRunSource({
        provider: 'gemini',
        model: 'gemma-4-31b-it',
        primary_model: 'gemma-4-31b-it',
      }),
    ).toBe('Server · gemma-4-31b-it');
    expect(
      formatRunSource({
        provider: 'gemini',
        model: 'gemma-4-31b-it',
        primary_model: 'gemini-3.5-flash-lite',
      }),
    ).toBe('Server · gemma-4-31b-it (dự phòng từ gemini-3.5-flash-lite)');
  });
});
