import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, effect, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

import { BudgetApiService } from '@app/core/api/budget-api.service';
import { environment } from '@env/environment';
import type {
  BudgetCategoryDto,
  BudgetCategoryInput,
  BudgetDto,
  BudgetStatus,
  CreateBudgetInput,
  UpdateBudgetInput,
} from '@app/models';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppEmptyStateComponent } from '@app/shared/components/empty-state/empty-state';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';
import { AppTabsComponent, type TabItem } from '@app/shared/components/tabs/tabs';

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

interface GroupOption {
  id: string;
  name: string;
}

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
      background: var(--surface-1, #1e1e24);
      border: 1px solid rgba(255,255,255,.08);
    }

    .budget-head {
      display: flex;
      justify-content: space-between;
      align-items: flex-start;
      gap: 12px;
      flex-wrap: wrap;
    }

    .budget-title { display: grid; gap: 4px; }
    .budget-title h2 { margin: 0; font-size: 20px; color: var(--ink, #fff); }
    .budget-meta { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; font-size: 12px; opacity: .75; }

    .pill {
      display: inline-block;
      padding: 3px 10px;
      border-radius: 999px;
      font-size: 11px;
      font-weight: 700;
      letter-spacing: .04em;
      background: rgba(124, 92, 255, .18);
      color: #b9a7ff;
    }
    .pill.closed { background: rgba(255,255,255,.12); color: #ccc; }
    .pill.cancelled { background: rgba(255, 107, 107, .16); color: #ff8f8f; }

    .budget-actions { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }

    .btn-sm {
      padding: 7px 12px;
      border-radius: 10px;
      border: 1px solid rgba(255,255,255,.14);
      background: transparent;
      color: var(--ink, #fff);
      font-size: 12px;
      font-weight: 600;
      cursor: pointer;
    }
    .btn-sm:hover { background: rgba(255,255,255,.07); }
    .btn-sm.primary { background: #6c4cf5; border-color: #6c4cf5; }
    .btn-sm.danger { color: #ff8f8f; border-color: rgba(255,107,107,.35); }
    .btn-sm:disabled { opacity: .45; cursor: not-allowed; }

    .progress {
      height: 8px;
      border-radius: 999px;
      background: rgba(255,255,255,.08);
      overflow: hidden;
    }
    .progress .bar {
      height: 100%;
      background: linear-gradient(90deg, #7c5cff, #a78bfa);
      border-radius: 999px;
      transition: width .25s ease;
    }

    .figures { margin: 0; font-size: 13px; opacity: .85; }
    .figures strong { color: #fff; }

    .cats {
      list-style: none;
      margin: 0;
      padding: 12px 0 0;
      border-top: 1px solid rgba(255,255,255,.08);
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
      background: rgba(255,255,255,.03);
    }
    .cats li.over { border: 1px solid rgba(255,107,107,.35); }
    .cats li.over .cat-pct { color: #ff8f8f; font-weight: 700; }
    .cat-name { font-weight: 600; }

    /* Modals */
    .modal-backdrop {
      position: fixed; inset: 0; background: rgba(0,0,0,.6);
      display: flex; align-items: center; justify-content: center; z-index: 1000;
    }
    .modal {
      background: #1e1e24; color: #fff; width: min(620px, 94vw);
      max-height: 90vh; overflow: auto; border-radius: 16px;
      padding: 20px; display: grid; gap: 12px;
      box-shadow: 0 20px 60px rgba(0,0,0,.5);
    }
    .modal header { display: flex; justify-content: space-between; align-items: center; }
    .modal h3 { margin: 0; }
    .modal label { display: grid; gap: 6px; font-size: 13px; }
    .modal input, .modal select, .modal textarea {
      width: 100%; padding: 8px 10px; border-radius: 8px;
      border: 1px solid rgba(255,255,255,.18); background: #15151a; color: #fff;
    }
    .row { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    .cat-row { display: grid; grid-template-columns: 1.3fr .8fr 1fr auto; gap: 8px; align-items: end; }
    .icon-btn {
      background: transparent; border: 0; color: #fff; font-size: 18px;
      line-height: 1; cursor: pointer; padding: 6px 10px; border-radius: 8px;
    }
    .icon-btn:hover { background: rgba(255,255,255,.08); }
    .error { color: #ff6b6b; font-size: 13px; margin: 0; }
    .actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 8px; }
    .cat-manage-list { display: grid; gap: 10px; }
    .cat-manage-item {
      display: grid; gap: 8px; padding: 10px; border-radius: 10px;
      background: rgba(255,255,255,.04); border: 1px solid rgba(255,255,255,.08);
    }
  `],
  template: `
    <app-page-header
      eyebrow="SPEND WITH A PLAN"
      title="Group budgets"
      subtitle="Track limits, categories, and alerts."
    >
      <button appButton icon="plus" (click)="openCreate()">New budget</button>
    </app-page-header>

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
                  <span>seuil {{ b.alertThresholdPercent }}%</span>
                </div>
              </div>

              <div class="budget-actions">
                <button type="button" class="btn-sm" (click)="toggleDetails(b.id)">
                  {{ expandedId() === b.id ? 'Masquer' : 'Détails' }}
                </button>

                <button
                  type="button"
                  class="btn-sm"
                  [disabled]="b.status !== 'ACTIVE'"
                  (click)="openEdit(b)"
                >
                  Modifier
                </button>

                <button
                  type="button"
                  class="btn-sm"
                  (click)="openCategories(b)"
                >
                  Catégories
                </button>

                @if (b.status === 'ACTIVE') {
                  <button type="button" class="btn-sm" (click)="changeStatus(b, 'CLOSED')">Clôturer</button>
                  <button type="button" class="btn-sm" (click)="changeStatus(b, 'CANCELLED')">Annuler</button>
                } @else {
                  <button type="button" class="btn-sm" (click)="changeStatus(b, 'ACTIVE')">Réactiver</button>
                }

                <button type="button" class="btn-sm danger" (click)="removeBudget(b)">Supprimer</button>
              </div>
            </div>

            <div class="progress">
              <div class="bar" [style.width.%]="progress(b)"></div>
            </div>

            <p class="figures">
              <strong>{{ money(b.spentAmount) }}</strong>
              / {{ money(b.totalAmount) }}
              · reste {{ money(remaining(b)) }}
              · alloué {{ money(b.allocatedAmount) }}
              · non alloué {{ money(b.unallocatedAmount) }}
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
                <p class="figures">Aucune catégorie pour ce budget.</p>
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
            <p class="error">Aucun groupe trouvé. Créez d'abord un groupe dans Households.</p>
          } @else {
            <label>
              Group
              <select [value]="form().groupId" (change)="updateSelect('groupId', $event)">
                <option value="" disabled>Select a group…</option>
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
              Total amount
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
                  Name
                  <input type="text" [value]="cat.categoryName" (input)="updateCategory($index, 'categoryName', $event)" maxlength="100" />
                </label>
                <label>
                  Ceiling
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
            <h3>Modifier le budget</h3>
            <button type="button" class="icon-btn" (click)="closeEdit()">✕</button>
          </header>

          <label>
            Name
            <input type="text" [value]="editForm().name" (input)="updateEdit('name', $event)" maxlength="100" />
          </label>

          <div class="row">
            <label>
              Total amount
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
            <button type="button" class="btn-sm" (click)="closeEdit()" [disabled]="saving()">Annuler</button>
            <button type="button" class="btn-sm primary" (click)="submitEdit()" [disabled]="saving()">
              {{ saving() ? 'Enregistrement…' : 'Enregistrer' }}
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
            <h3>Catégories · {{ b.name }}</h3>
            <button type="button" class="icon-btn" (click)="closeCategories()">✕</button>
          </header>

          @if (b.status !== 'ACTIVE') {
            <p class="error">Seul un budget ACTIVE peut être modifié.</p>
          }

          <div class="cat-manage-list">
            @for (c of b.categories; track c.id) {
              <div class="cat-manage-item">
                <div class="row">
                  <label>
                    Nom
                    <input type="text" [value]="c.categoryName" [disabled]="b.status !== 'ACTIVE'" (input)="updateExistingCategory(c.id, 'categoryName', $event)" />
                  </label>
                  <label>
                    Plafond
                    <input type="number" min="0.01" step="0.01" [value]="c.allocatedAmount" [disabled]="b.status !== 'ACTIVE'" (input)="updateExistingCategory(c.id, 'allocatedAmount', $event)" />
                  </label>
                </div>
                <label>
                  Description
                  <input type="text" [value]="c.description ?? ''" [disabled]="b.status !== 'ACTIVE'" (input)="updateExistingCategory(c.id, 'description', $event)" />
                </label>
                @if (b.status === 'ACTIVE') {
                  <div class="actions">
                    <button type="button" class="btn-sm danger" (click)="deleteCategory(b, c)">Supprimer</button>
                    <button type="button" class="btn-sm primary" (click)="saveCategory(b, c)">Enregistrer</button>
                  </div>
                }
              </div>
            }
          </div>

          @if (b.status === 'ACTIVE') {
            <hr style="border-color: rgba(255,255,255,.1); width: 100%;" />
            <strong>Ajouter une catégorie</strong>
            <div class="row">
              <label>
                Nom
                <input type="text" [value]="newCategory().categoryName" (input)="updateNewCategory('categoryName', $event)" maxlength="100" />
              </label>
              <label>
                Plafond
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
                {{ saving() ? 'Ajout…' : 'Ajouter' }}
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
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute);

  protected readonly groupId = signal<string | null>(null);
  protected readonly groups = signal<GroupOption[]>([]);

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

    effect(() => {
      const gid = this.groupId();
      const status = this.statusFilter();
      if (!gid || !UUID_RE.test(gid)) return;
      this.load(gid, status === 'all' ? undefined : status);
    });
  }

  /* ---------- Groupes ---------- */

  private loadGroups(): void {
    const endpoints = [
      `${environment.apiUrl}/api/groups`,
      `${environment.apiUrl}/api/users/me/groups`,
    ];
    const tryNext = (index: number): void => {
      if (index >= endpoints.length) {
        this.groups.set([]);
        if (!this.groupId()) this.loading.set(false);
        return;
      }
      this.http.get<unknown>(endpoints[index]).subscribe({
        next: (res) => {
          const list = this.extractArray(res);
          const options: GroupOption[] = list.map((item) => {
            const rec = item as Record<string, unknown>;
            const rawId = rec['id'] ?? rec['groupId'] ?? rec['uuid'];
            const id = typeof rawId === 'string' ? rawId : '';
            const rawName = rec['name'] ?? rec['groupName'] ?? rec['title'];
            const name = typeof rawName === 'string' && rawName.trim() ? rawName : 'Group';
            return { id, name };
          }).filter((g) => UUID_RE.test(g.id));

          this.groups.set(options);
          if (!this.groupId() && options.length > 0) this.groupId.set(options[0].id);
          else if (!this.groupId() && options.length === 0) {
            this.loading.set(false);
            this.budgets.set([]);
          }
        },
        error: () => tryNext(index + 1),
      });
    };
    tryNext(0);
  }

  private extractArray(res: unknown): unknown[] {
    if (Array.isArray(res)) return res;
    if (res && typeof res === 'object') {
      const rec = res as Record<string, unknown>;
      for (const key of ['content', 'items', 'groups', 'data', 'results']) {
        const val = rec[key];
        if (Array.isArray(val)) return val;
      }
    }
    return [];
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
      error: (err) => alert(this.extractError(err)),
    });
  }

  protected removeBudget(b: BudgetDto): void {
    if (!confirm(`Supprimer le budget "${b.name}" ?`)) return;
    this.api.delete(b.id).subscribe({
      next: () => this.reload(),
      error: (err) => alert(this.extractError(err)),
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
    if (!draft.categoryName.trim()) return alert('Nom de catégorie requis.');
    if (!Number.isFinite(draft.allocatedAmount) || draft.allocatedAmount <= 0) return alert('Plafond > 0 requis.');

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
    if (!confirm(`Supprimer la catégorie "${c.categoryName}" ?`)) return;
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
    if (!c.categoryName.trim()) return this.formError.set('Nom de catégorie requis.');
    if (!Number.isFinite(c.allocatedAmount) || c.allocatedAmount <= 0) return this.formError.set('Plafond > 0 requis.');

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
    if (!gid) return;
    const s = this.statusFilter();
    this.load(gid, s === 'all' ? undefined : s);
  }

  protected progress(b: BudgetDto): number {
    return b.totalAmount > 0 ? Math.min(100, (b.spentAmount / b.totalAmount) * 100) : 0;
  }

  protected remaining(b: BudgetDto): number {
    return Math.max(0, b.totalAmount - b.spentAmount);
  }

  protected money(v: number): string {
    return `$${v.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
  }

  private load(groupId: string, status?: BudgetStatus): void {
    this.loading.set(true);
    this.error.set(false);
    this.api.list(groupId, status).subscribe({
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
    if (err.status === 409) return 'Conflit : chevauchement de période ou plafonds dépassant le total.';
    if (err.status === 400) return 'Données invalides.';
    return 'Une erreur est survenue.';
  }
}