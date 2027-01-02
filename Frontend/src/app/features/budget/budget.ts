import type { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import type { Subscription } from 'rxjs';

import { BudgetApiService } from '@app/core/api/budget-api.service';
import { GroupApiService } from '@app/core/api/group-api.service';
import type {
  BudgetCategoryDto,
  BudgetCategoryInput,
  BudgetDto,
  BudgetStatus,
  CreateBudgetInput,
  GroupSummary,
  UpdateBudgetInput,
} from '@app/models';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppEmptyStateComponent } from '@app/shared/components/empty-state/empty-state';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';
import { AppTabsComponent, type TabItem } from '@app/shared/components/tabs/tabs';
import { EXPENSE_CATEGORIES, money } from '@app/shared/utils/expense-format';

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

interface BudgetForm {
  groupId: string;
  name: string;
  totalAmount: string;
  startDate: string;
  endDate: string;
  alertThresholdPercent: string;
  categories: Array<{ categoryName: string; allocatedAmount: string; description: string }>;
}

const emptyForm = (groupId = ''): BudgetForm => ({
  groupId,
  name: '',
  totalAmount: '',
  startDate: '',
  endDate: '',
  alertThresholdPercent: '80',
  categories: [],
});

@Component({
  selector: 'app-budget-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    AppPageHeaderComponent,
    AppCardComponent,
    AppButtonComponent,
    AppTabsComponent,
    AppSkeletonComponent,
    AppErrorStateComponent,
    AppEmptyStateComponent,
  ],
  styles: [`
    :host { display: block; }

    .budget-list { display: grid; gap: 16px; margin-top: 16px; }

    .budget-card {
      display: grid;
      gap: 14px;
      padding: 18px;
      border-radius: 16px;
      background: var(--surface);
      border: 1px solid var(--line);
    }

    .budget-head {
      display: flex;
      justify-content: space-between;
      align-items: flex-start;
      gap: 12px;
      flex-wrap: wrap;
    }

    .budget-title { display: grid; gap: 4px; }
    .budget-title h2 { margin: 0; font-size: 20px; color: var(--ink); }
    .budget-meta { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; font-size: 12px; opacity: .75; }

    .pill {
      display: inline-block;
      padding: 3px 10px;
      border-radius: 999px;
      font-size: 11px;
      font-weight: 700;
      letter-spacing: .04em;
      background: var(--primary-soft);
      color: var(--primary);
    }
    .pill.closed { background: var(--surface-2); color: var(--muted); }
    .pill.cancelled { background: var(--coral-soft); color: var(--coral); }

    .budget-actions { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }

    .btn-sm {
      padding: 7px 12px;
      border-radius: 10px;
      border: 1px solid var(--line);
      background: transparent;
      color: var(--ink);
      font-size: 12px;
      font-weight: 600;
      cursor: pointer;
    }
    .btn-sm:hover { background: var(--surface-2); }
    .btn-sm.primary { background: var(--primary); border-color: var(--primary); color: #fff; }
    .btn-sm.danger { color: var(--coral); border-color: var(--coral); }
    .btn-sm:disabled { opacity: .45; cursor: not-allowed; }

    .progress {
      height: 8px;
      border-radius: 999px;
      background: var(--surface-2);
      overflow: hidden;
    }
    .progress .bar {
      height: 100%;
      background: var(--primary);
      border-radius: 999px;
      transition: width .25s ease;
    }

    .figures { margin: 0; font-size: 13px; opacity: .85; }
    .figures strong { color: var(--ink); }

    .cats {
      list-style: none;
      margin: 0;
      padding: 12px 0 0;
      border-top: 1px solid var(--line);
      display: grid;
      gap: 8px;
    }
    .cats li {
      display: grid;
      grid-template-columns: 1.4fr .7fr 1.2fr;
      gap: 10px;
      align-items: center;
      font-size: 13px;
      padding: 8px 10px;
      border-radius: 10px;
      background: var(--surface-2);
    }
    .cats li.over { border: 1px solid var(--coral); }
    .cats li.over .cat-pct { color: var(--coral); font-weight: 700; }
    .cat-name { font-weight: 600; }

    /* Modals */
    .modal-backdrop {
      position: fixed; inset: 0; background: rgba(0,0,0,.6);
      display: flex; align-items: center; justify-content: center; z-index: 1000;
    }
    .modal {
      background: var(--surface); color: var(--ink); width: min(620px, 94vw);
      max-height: 90vh; overflow: auto; border-radius: 16px;
      padding: 20px; display: grid; gap: 12px;
      box-shadow: 0 20px 60px rgba(0,0,0,.5);
    }
    .modal header { display: flex; justify-content: space-between; align-items: center; }
    .modal h3 { margin: 0; }
    .modal label { display: grid; gap: 6px; font-size: 13px; }
    .modal input, .modal select, .modal textarea {
      width: 100%; padding: 8px 10px; border-radius: 8px;
      border: 1px solid var(--line); background: var(--surface); color: var(--ink);
    }
    .row { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    .cat-row { display: grid; grid-template-columns: 1.3fr .8fr 1fr auto; gap: 8px; align-items: end; }
    .icon-btn {
      background: transparent; border: 0; color: var(--ink); font-size: 18px;
      line-height: 1; cursor: pointer; padding: 6px 10px; border-radius: 8px;
    }
    .icon-btn:hover { background: var(--surface-2); }
    .error { color: var(--coral); font-size: 13px; margin: 0; }
    .actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 8px; }
    .cat-manage-list { display: grid; gap: 10px; }
    .cat-manage-item {
      display: grid; gap: 8px; padding: 10px; border-radius: 10px;
      background: var(--surface-2); border: 1px solid var(--line);
    }
  `],
  template: `
    <app-page-header
      eyebrow="SPEND WITH A PLAN"
      title="Budgets"
      subtitle="Set a ceiling per category. Your household’s expenses count towards it."
    >
      <button appButton icon="plus" (click)="openCreate()">New budget</button>
    </app-page-header>

    @if (groups().length > 0) {
      <section appCard class="debts-toolbar">
        <label class="debts-field">
          <span>Household</span>
          <select (change)="selectGroup($event)">
            @for (group of groups(); track group.id) {
              <option [value]="group.id" [selected]="group.id === groupId()">{{ group.name }}</option>
            }
          </select>
        </label>
      </section>
    }

    <app-tabs [items]="tabs" [(active)]="statusFilter" />

    @if (loading()) {
      <app-skeleton />
    } @else if (error()) {
      <app-error-state
        title="We couldn’t load your budgets"
        message="Try again in a moment."
        [retryable]="true"
        (retried)="reload()"
      />
    } @else if (groups().length === 0) {
      <app-empty-state
        emoji="🏠"
        title="No household yet"
        message="Create or join a household to plan a budget together."
      />
    } @else if (budgets().length === 0) {
      <app-empty-state
        emoji="🎯"
        title="No budgets yet"
        message="Create one to start tracking spending."
      />
    } @else {
      <div class="budget-list">
        @for (b of budgets(); track b.id) {
          <section appCard class="budget-card">
            <div class="budget-head">
              <div class="budget-title">
                <h2>{{ b.name }}</h2>
                <div class="budget-meta">
                  <span class="pill" [class.closed]="b.status === 'CLOSED'" [class.cancelled]="b.status === 'CANCELLED'">
                    {{ b.status }}
                  </span>
                  <span>{{ b.startDate }} → {{ b.endDate }}</span>
                  <span>alert at {{ b.alertThresholdPercent }}%</span>
                </div>
              </div>

              <div class="budget-actions">
                <button type="button" class="btn-sm" (click)="toggleDetails(b.id)">
                  {{ expandedId() === b.id ? 'Hide' : 'Details' }}
                </button>

                <button
                  type="button"
                  class="btn-sm"
                  [disabled]="b.status !== 'ACTIVE'"
                  (click)="openEdit(b)"
                >
                  Edit
                </button>

                <button
                  type="button"
                  class="btn-sm"
                  (click)="openCategories(b)"
                >
                  Categories
                </button>

                @if (b.status === 'ACTIVE') {
                  <button type="button" class="btn-sm" (click)="changeStatus(b, 'CLOSED')">Close</button>
                  <button type="button" class="btn-sm" (click)="changeStatus(b, 'CANCELLED')">Cancel</button>
                } @else {
                  <button type="button" class="btn-sm" (click)="changeStatus(b, 'ACTIVE')">Reactivate</button>
                }

                <button type="button" class="btn-sm danger" (click)="removeBudget(b)">Delete</button>
              </div>
            </div>

            <div class="progress">
              <div class="bar" [style.width.%]="progress(b)"></div>
            </div>

            <p class="figures">
              <strong>{{ money(b.spentAmount) }}</strong>
              / {{ money(b.totalAmount) }}
              · {{ money(remaining(b)) }} left
              · {{ money(b.allocatedAmount) }} allocated
              · {{ money(b.unallocatedAmount) }} unallocated
            </p>

            @if (expandedId() === b.id) {
              @if (b.categories.length) {
                <ul class="cats">
                  @for (c of b.categories; track c.id) {
                    <li [class.over]="c.overBudget">
                      <span class="cat-name">{{ c.categoryName }}</span>
                      <span class="cat-pct">{{ c.usagePercent }}%</span>
                      <span>{{ money(c.spentAmount) }} / {{ money(c.allocatedAmount) }}</span>
                    </li>
                  }
                </ul>
              } @else {
                <p class="figures">This budget has no category yet.</p>
              }
            }
          </section>
        }
      </div>
    }

    <!-- ==================== MODAL CREATE ==================== -->
    @if (creating()) {
      <div class="modal-backdrop" (click)="closeCreate()">
        <div class="modal" (click)="$event.stopPropagation()">
          <header>
            <h3>New budget</h3>
            <button type="button" class="icon-btn" (click)="closeCreate()">✕</button>
          </header>

          @if (groups().length === 0) {
            <p class="error">No household yet. Create one in Households first.</p>
          } @else {
            <label>
              Household
              <select [value]="form().groupId" (change)="updateSelect('groupId', $event)">
                <option value="" disabled>Select a household…</option>
                @for (g of groups(); track g.id) {
                  <option [value]="g.id">{{ g.name }}</option>
                }
              </select>
            </label>
          }

          <label>
            Name
            <input type="text" [value]="form().name" (input)="update('name', $event)" placeholder="March budget" maxlength="100" />
          </label>

          <div class="row">
            <label>
              Total amount (TND)
              <input type="number" min="0.01" step="0.01" [value]="form().totalAmount" (input)="update('totalAmount', $event)" />
            </label>
            <label>
              Alert threshold (%)
              <input type="number" min="1" max="100" step="1" [value]="form().alertThresholdPercent" (input)="update('alertThresholdPercent', $event)" />
            </label>
          </div>

          <div class="row">
            <label>
              Start date
              <input type="date" [value]="form().startDate" (input)="update('startDate', $event)" />
            </label>
            <label>
              End date
              <input type="date" [value]="form().endDate" (input)="update('endDate', $event)" />
            </label>
          </div>

          <div>
            <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:6px">
              <strong>Categories (optional)</strong>
              <button type="button" class="btn-sm" (click)="addCategoryRow()">Add category</button>
            </div>

            @for (cat of form().categories; track $index) {
              <div class="cat-row">
                <label>
                  Category
                  <select (change)="updateCategory($index, 'categoryName', $event)">
                    @if (!cat.categoryName) { <option value="" selected disabled>Choose…</option> }
                    @for (label of categoryChoices(cat.categoryName); track label) {
                      <option [value]="label" [selected]="isCategory(label, cat.categoryName)">{{ label }}</option>
                    }
                  </select>
                </label>
                <label>
                  Ceiling (TND)
                  <input type="number" min="0.01" step="0.01" [value]="cat.allocatedAmount" (input)="updateCategory($index, 'allocatedAmount', $event)" />
                </label>
                <label>
                  Description
                  <input type="text" [value]="cat.description" (input)="updateCategory($index, 'description', $event)" maxlength="255" />
                </label>
                <button type="button" class="icon-btn" (click)="removeCategoryRow($index)">✕</button>
              </div>
            }
          </div>

          @if (formError()) { <p class="error">{{ formError() }}</p> }

          <div class="actions">
            <button type="button" class="btn-sm" (click)="closeCreate()" [disabled]="saving()">Cancel</button>
            <button type="button" class="btn-sm primary" (click)="submitCreate()" [disabled]="saving()">
              {{ saving() ? 'Creating…' : 'Create budget' }}
            </button>
          </div>
        </div>
      </div>
    }

    <!-- ==================== MODAL EDIT ==================== -->
    @if (editing(); as b) {
      <div class="modal-backdrop" (click)="closeEdit()">
        <div class="modal" (click)="$event.stopPropagation()">
          <header>
            <h3>Edit budget</h3>
            <button type="button" class="icon-btn" (click)="closeEdit()">✕</button>
          </header>

          <label>
            Name
            <input type="text" [value]="editForm().name" (input)="updateEdit('name', $event)" maxlength="100" />
          </label>

          <div class="row">
            <label>
              Total amount (TND)
              <input type="number" min="0.01" step="0.01" [value]="editForm().totalAmount" (input)="updateEdit('totalAmount', $event)" />
            </label>
            <label>
              Alert threshold (%)
              <input type="number" min="1" max="100" step="1" [value]="editForm().alertThresholdPercent" (input)="updateEdit('alertThresholdPercent', $event)" />
            </label>
          </div>

          <div class="row">
            <label>
              Start date
              <input type="date" [value]="editForm().startDate" (input)="updateEdit('startDate', $event)" />
            </label>
            <label>
              End date
              <input type="date" [value]="editForm().endDate" (input)="updateEdit('endDate', $event)" />
            </label>
          </div>

          @if (formError()) { <p class="error">{{ formError() }}</p> }

          <div class="actions">
            <button type="button" class="btn-sm" (click)="closeEdit()" [disabled]="saving()">Cancel</button>
            <button type="button" class="btn-sm primary" (click)="submitEdit()" [disabled]="saving()">
              {{ saving() ? 'Saving…' : 'Save' }}
            </button>
          </div>
        </div>
      </div>
    }

    <!-- ==================== MODAL CATEGORIES ==================== -->
    @if (categoriesFor(); as b) {
      <div class="modal-backdrop" (click)="closeCategories()">
        <div class="modal" (click)="$event.stopPropagation()">
          <header>
            <h3>Categories · {{ b.name }}</h3>
            <button type="button" class="icon-btn" (click)="closeCategories()">✕</button>
          </header>

          @if (b.status !== 'ACTIVE') {
            <p class="error">Only an active budget can be edited.</p>
          }

          <div class="cat-manage-list">
            @for (c of b.categories; track c.id) {
              <div class="cat-manage-item">
                <div class="row">
                  <label>
                    Category
                    <select [disabled]="b.status !== 'ACTIVE'" (change)="updateExistingCategory(c.id, 'categoryName', $event)">
                      @if (!c.categoryName) { <option value="" selected disabled>Choose…</option> }
                      @for (label of categoryChoices(c.categoryName); track label) {
                        <option [value]="label" [selected]="isCategory(label, c.categoryName)">{{ label }}</option>
                      }
                    </select>
                  </label>
                  <label>
                    Ceiling (TND)
                    <input type="number" min="0.01" step="0.01" [value]="c.allocatedAmount" [disabled]="b.status !== 'ACTIVE'" (input)="updateExistingCategory(c.id, 'allocatedAmount', $event)" />
                  </label>
                </div>
                <label>
                  Description
                  <input type="text" [value]="c.description ?? ''" [disabled]="b.status !== 'ACTIVE'" (input)="updateExistingCategory(c.id, 'description', $event)" />
                </label>
                @if (b.status === 'ACTIVE') {
                  <div class="actions">
                    <button type="button" class="btn-sm danger" (click)="deleteCategory(b, c)">Delete</button>
                    <button type="button" class="btn-sm primary" (click)="saveCategory(b, c)">Save</button>
                  </div>
                }
              </div>
            }
          </div>

          @if (b.status === 'ACTIVE') {
            <hr style="border-color: var(--line); width: 100%;" />
            <strong>Add a category</strong>
            <div class="row">
              <label>
                Category
                <select (change)="updateNewCategory('categoryName', $event)">
                  @if (!newCategory().categoryName) { <option value="" selected disabled>Choose…</option> }
                  @for (label of categoryChoices(newCategory().categoryName); track label) {
                    <option [value]="label" [selected]="isCategory(label, newCategory().categoryName)">{{ label }}</option>
                  }
                </select>
              </label>
              <label>
                Ceiling (TND)
                <input type="number" min="0.01" step="0.01" [value]="newCategory().allocatedAmount" (input)="updateNewCategory('allocatedAmount', $event)" />
              </label>
            </div>
            <label>
              Description
              <input type="text" [value]="newCategory().description" (input)="updateNewCategory('description', $event)" maxlength="255" />
            </label>

            @if (formError()) { <p class="error">{{ formError() }}</p> }

            <div class="actions">
              <button type="button" class="btn-sm primary" (click)="createCategory(b)" [disabled]="saving()">
                {{ saving() ? 'Adding…' : 'Add' }}
              </button>
            </div>
          }
        </div>
      </div>
    }
  `,
})
export class BudgetPage {
  private readonly api = inject(BudgetApiService);
  private readonly groupApi = inject(GroupApiService);
  private readonly route = inject(ActivatedRoute);

  protected readonly groupId = signal<string | null>(null);
  protected readonly groups = signal<GroupSummary[]>([]);

  protected readonly tabs: readonly TabItem<BudgetStatus | 'all'>[] = [
    { id: 'all', label: 'All' },
    { id: 'ACTIVE', label: 'Active' },
    { id: 'CLOSED', label: 'Closed' },
    { id: 'CANCELLED', label: 'Cancelled' },
  ];
  protected readonly statusFilter = signal<BudgetStatus | 'all'>('all');

  protected readonly budgets = signal<BudgetDto[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly expandedId = signal<string | null>(null);

  protected readonly creating = signal(false);
  protected readonly editing = signal<BudgetDto | null>(null);
  protected readonly categoriesFor = signal<BudgetDto | null>(null);
  protected readonly saving = signal(false);
  protected readonly formError = signal<string | null>(null);

  protected readonly form = signal<BudgetForm>(emptyForm());
  protected readonly editForm = signal<UpdateBudgetInput>({
    name: '', totalAmount: 0, startDate: '', endDate: '', alertThresholdPercent: 80,
  });
  protected readonly newCategory = signal<BudgetCategoryInput>({
    categoryName: '', allocatedAmount: 0, description: '',
  });
  private readonly categoryDrafts = signal<Record<string, BudgetCategoryInput>>({});

  constructor() {
    this.route.paramMap.subscribe((p) => {
      const id = p.get('groupId') ?? p.get('id');
      if (id && UUID_RE.test(id)) this.groupId.set(id);
    });
    this.route.queryParamMap.subscribe((q) => {
      const id = q.get('groupId');
      if (id && UUID_RE.test(id)) this.groupId.set(id);
    });

    this.loadGroups();

    effect((onCleanup) => {
      const gid = this.groupId();
      const status = this.statusFilter();
      if (!gid || this.groups().length === 0) return;
      // untracked: the HTTP interceptors read the session signals.
      const request = untracked(() => this.load(gid, status === 'all' ? undefined : status));
      onCleanup(() => request.unsubscribe());
    });
  }

  /* ---------- Households ---------- */

  protected loadGroups(): void {
    this.loading.set(true);
    this.error.set(false);
    this.groupApi.list().subscribe({
      next: (groups) => {
        this.groups.set(groups);
        const current = groups.find((group) => group.id === this.groupId()) ?? groups[0];
        this.groupId.set(current?.id ?? null);
        if (!current) this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }

  protected selectGroup(event: Event): void {
    this.groupId.set((event.target as HTMLSelectElement).value);
  }

  /** Categories of the expense form, plus the current one when it is something else. */
  protected categoryChoices(current: string): string[] {
    const labels = EXPENSE_CATEGORIES.map((option) => option.label);
    const known = labels.some((label) => label.toLowerCase() === current.toLowerCase());
    return current && !known ? [...labels, current] : labels;
  }

  protected isCategory(label: string, current: string): boolean {
    return label.toLowerCase() === current.toLowerCase();
  }

  /* ---------- Create ---------- */

  protected openCreate(): void {
    const defaultGroup = this.groupId() ?? this.groups()[0]?.id ?? '';
    this.form.set(emptyForm(defaultGroup));
    this.formError.set(null);
    this.creating.set(true);
  }

  protected closeCreate(): void {
    if (this.saving()) return;
    this.creating.set(false);
  }

  protected update(field: keyof Omit<BudgetForm, 'categories' | 'groupId'>, event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.form.update((f) => ({ ...f, [field]: value }));
  }

  protected updateSelect(field: 'groupId', event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    this.form.update((f) => ({ ...f, [field]: value }));
  }

  protected updateCategory(index: number, field: 'categoryName' | 'allocatedAmount' | 'description', event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.form.update((f) => ({
      ...f,
      categories: f.categories.map((c, i) => (i === index ? { ...c, [field]: value } : c)),
    }));
  }

  protected addCategoryRow(): void {
    this.form.update((f) => ({
      ...f,
      categories: [...f.categories, { categoryName: '', allocatedAmount: '', description: '' }],
    }));
  }

  protected removeCategoryRow(index: number): void {
    this.form.update((f) => ({
      ...f,
      categories: f.categories.filter((_, i) => i !== index),
    }));
  }

  protected submitCreate(): void {
    const f = this.form();
    const gid = f.groupId || this.groupId() || '';
    if (!gid || !UUID_RE.test(gid)) return this.formError.set('No group selected.');

    const name = f.name.trim();
    const totalAmount = Number(f.totalAmount);
    const alertThresholdPercent = Number(f.alertThresholdPercent);

    if (!name) return this.formError.set('Name is required.');
    if (!Number.isFinite(totalAmount) || totalAmount <= 0) return this.formError.set('Total amount must be greater than 0.');
    if (!f.startDate || !f.endDate) return this.formError.set('Start and end dates are required.');
    if (f.endDate < f.startDate) return this.formError.set('End date must be after or equal to start date.');
    if (!Number.isFinite(alertThresholdPercent) || alertThresholdPercent < 1 || alertThresholdPercent > 100) {
      return this.formError.set('Alert threshold must be between 1 and 100.');
    }

    const categories: BudgetCategoryInput[] = f.categories
      .map((c) => ({
        categoryName: c.categoryName.trim(),
        allocatedAmount: Number(c.allocatedAmount),
        description: c.description.trim() ? c.description.trim() : null,
      }))
      .filter((c) => c.categoryName.length > 0 && Number.isFinite(c.allocatedAmount) && c.allocatedAmount > 0);

    const allocated = categories.reduce((sum, c) => sum + c.allocatedAmount, 0);
    if (allocated > totalAmount) {
      return this.formError.set('The sum of category ceilings exceeds the total budget amount.');
    }

    const payload: CreateBudgetInput = {
      groupId: gid,
      name,
      totalAmount,
      startDate: f.startDate,
      endDate: f.endDate,
      alertThresholdPercent,
      categories: categories.length ? categories : undefined,
    };

    this.saving.set(true);
    this.formError.set(null);
    this.api.create(payload).subscribe({
      next: () => {
        this.saving.set(false);
        this.creating.set(false);
        this.groupId.set(gid);
        this.reload();
      },
      error: (err) => {
        this.saving.set(false);
        this.formError.set(this.extractError(err));
      },
    });
  }

  /* ---------- Edit Budget ---------- */

  protected openEdit(b: BudgetDto): void {
    this.editForm.set({
      name: b.name,
      totalAmount: b.totalAmount,
      startDate: b.startDate,
      endDate: b.endDate,
      alertThresholdPercent: b.alertThresholdPercent,
    });
    this.formError.set(null);
    this.editing.set(b);
  }

  protected closeEdit(): void {
    if (this.saving()) return;
    this.editing.set(null);
  }

  protected updateEdit(field: keyof UpdateBudgetInput, event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.editForm.update((f) => ({
      ...f,
      [field]: field === 'totalAmount' || field === 'alertThresholdPercent' ? Number(value) : value,
    }));
  }

  protected submitEdit(): void {
    const b = this.editing();
    if (!b) return;
    const f = this.editForm();

    if (!f.name.trim()) return this.formError.set('Name is required.');
    if (!Number.isFinite(f.totalAmount) || f.totalAmount <= 0) return this.formError.set('Total amount must be greater than 0.');
    if (!f.startDate || !f.endDate) return this.formError.set('Start and end dates are required.');
    if (f.endDate < f.startDate) return this.formError.set('End date must be after or equal to start date.');
    if (f.alertThresholdPercent == null || f.alertThresholdPercent < 1 || f.alertThresholdPercent > 100) {
      return this.formError.set('Alert threshold must be between 1 and 100.');
    }

    this.saving.set(true);
    this.formError.set(null);
    this.api.update(b.id, { ...f, name: f.name.trim() }).subscribe({
      next: () => {
        this.saving.set(false);
        this.editing.set(null);
        this.reload();
      },
      error: (err) => {
        this.saving.set(false);
        this.formError.set(this.extractError(err));
      },
    });
  }

  /* ---------- Status / Delete ---------- */

  protected changeStatus(b: BudgetDto, status: BudgetStatus): void {
    this.api.setStatus(b.id, status).subscribe({
      next: () => this.reload(),
      error: () => undefined, // shown by errorInterceptor
    });
  }

  protected removeBudget(b: BudgetDto): void {
    if (!confirm(`Delete the budget "${b.name}"?`)) return;
    this.api.delete(b.id).subscribe({
      next: () => this.reload(),
      error: () => undefined, // shown by errorInterceptor
    });
  }

  /* ---------- Categories ---------- */

  protected openCategories(b: BudgetDto): void {
    this.categoriesFor.set(b);
    this.formError.set(null);
    this.newCategory.set({ categoryName: '', allocatedAmount: 0, description: '' });
    const drafts: Record<string, BudgetCategoryInput> = {};
    for (const c of b.categories) {
      drafts[c.id] = {
        categoryName: c.categoryName,
        allocatedAmount: c.allocatedAmount,
        description: c.description ?? '',
      };
    }
    this.categoryDrafts.set(drafts);
  }

  protected closeCategories(): void {
    if (this.saving()) return;
    this.categoriesFor.set(null);
  }

  protected updateExistingCategory(catId: string, field: 'categoryName' | 'allocatedAmount' | 'description', event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.categoryDrafts.update((d) => ({
      ...d,
      [catId]: {
        ...d[catId],
        [field]: field === 'allocatedAmount' ? Number(value) : value,
      },
    }));
  }

  protected saveCategory(b: BudgetDto, c: BudgetCategoryDto): void {
    const draft = this.categoryDrafts()[c.id];
    if (!draft) return;
    if (!draft.categoryName.trim()) return this.formError.set('Category is required.');
    if (!Number.isFinite(draft.allocatedAmount) || draft.allocatedAmount <= 0) return this.formError.set('The ceiling must be greater than 0.');

    this.saving.set(true);
    this.api.updateCategory(b.id, c.id, {
      categoryName: draft.categoryName.trim(),
      allocatedAmount: draft.allocatedAmount,
      description: draft.description?.toString().trim() ? draft.description : null,
    }).subscribe({
      next: () => {
        this.saving.set(false);
        this.refreshOneBudget(b.id);
      },
      error: (err) => {
        this.saving.set(false);
        this.formError.set(this.extractError(err));
      },
    });
  }

  protected deleteCategory(b: BudgetDto, c: BudgetCategoryDto): void {
    if (!confirm(`Delete the category "${c.categoryName}"?`)) return;
    this.api.deleteCategory(b.id, c.id).subscribe({
      next: () => this.refreshOneBudget(b.id),
      error: (err) => this.formError.set(this.extractError(err)),
    });
  }

  protected updateNewCategory(field: 'categoryName' | 'allocatedAmount' | 'description', event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.newCategory.update((c) => ({
      ...c,
      [field]: field === 'allocatedAmount' ? Number(value) : value,
    }));
  }

  protected createCategory(b: BudgetDto): void {
    const c = this.newCategory();
    if (!c.categoryName.trim()) return this.formError.set('Category is required.');
    if (!Number.isFinite(c.allocatedAmount) || c.allocatedAmount <= 0) return this.formError.set('The ceiling must be greater than 0.');

    this.saving.set(true);
    this.formError.set(null);
    this.api.addCategory(b.id, {
      categoryName: c.categoryName.trim(),
      allocatedAmount: c.allocatedAmount,
      description: c.description?.toString().trim() ? c.description : null,
    }).subscribe({
      next: () => {
        this.saving.set(false);
        this.newCategory.set({ categoryName: '', allocatedAmount: 0, description: '' });
        this.refreshOneBudget(b.id);
      },
      error: (err) => {
        this.saving.set(false);
        this.formError.set(this.extractError(err));
      },
    });
  }

  private refreshOneBudget(budgetId: string): void {
    this.api.get(budgetId).subscribe({
      next: (fresh) => {
        this.budgets.update((list) => list.map((b) => (b.id === budgetId ? fresh : b)));
        if (this.categoriesFor()?.id === budgetId) {
          this.categoriesFor.set(fresh);
          const drafts: Record<string, BudgetCategoryInput> = {};
          for (const c of fresh.categories) {
            drafts[c.id] = {
              categoryName: c.categoryName,
              allocatedAmount: c.allocatedAmount,
              description: c.description ?? '',
            };
          }
          this.categoryDrafts.set(drafts);
        }
      },
    });
  }

  /* ---------- UI helpers ---------- */

  protected toggleDetails(id: string): void {
    this.expandedId.update((cur) => (cur === id ? null : id));
  }

  protected reload(): void {
    const gid = this.groupId();
    if (!gid || this.groups().length === 0) return this.loadGroups();
    const s = this.statusFilter();
    this.load(gid, s === 'all' ? undefined : s);
  }

  protected progress(b: BudgetDto): number {
    return b.totalAmount > 0 ? Math.min(100, (b.spentAmount / b.totalAmount) * 100) : 0;
  }

  protected remaining(b: BudgetDto): number {
    return Math.max(0, b.totalAmount - b.spentAmount);
  }

  protected readonly money = money;

  private load(groupId: string, status?: BudgetStatus): Subscription {
    this.loading.set(true);
    this.error.set(false);
    return this.api.list(groupId, status).subscribe({
      next: (items) => {
        this.budgets.set(items);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }

  private extractError(err: HttpErrorResponse): string {
    const body = err.error as Record<string, unknown> | string | null;
    if (typeof body === 'string' && body.trim()) return body;
    if (body && typeof body === 'object') {
      const msg = body['message'] ?? body['error'] ?? body['detail'];
      if (typeof msg === 'string' && msg.trim()) return msg;
    }
    if (err.status === 403) return 'You are not a member of this group.';
    if (err.status === 409) return 'This period overlaps another active budget, or the ceilings exceed the total.';
    if (err.status === 400) return 'Some values are invalid.';
    return 'Something went wrong. Try again.';
  }
}
