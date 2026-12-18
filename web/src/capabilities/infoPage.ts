import { capabilityTexts } from '../brain';
import '../styles.css';

function section(text: ReturnType<typeof capabilityTexts>[number]): HTMLElement {
  const element = document.createElement('section');
  element.id = text.id;
  element.className = 'capability';

  const heading = document.createElement('h2');
  heading.textContent = text.title;

  const summary = document.createElement('p');
  summary.className = 'capability-summary';
  summary.textContent = `${text.missing} ${text.meaning}`;

  const details = document.createElement('p');
  details.textContent = text.details;

  const todoHeading = document.createElement('h3');
  todoHeading.textContent = 'What you can do';

  const todo = document.createElement('p');
  todo.textContent = text.whatToDo;

  const anchor = document.createElement('a');
  anchor.className = 'capability-anchor';
  anchor.href = `#${text.id}`;
  anchor.textContent = 'Link to this section';

  element.append(heading, summary, details, todoHeading, todo, anchor);
  return element;
}

function highlightTarget(): void {
  document.querySelectorAll('.capability.is-target').forEach((element) => element.classList.remove('is-target'));
  const id = decodeURIComponent(window.location.hash.replace(/^#/, ''));
  if (!id) return;
  const target = document.getElementById(id);
  if (!target) return;
  target.classList.add('is-target');
  target.scrollIntoView({ block: 'start' });
}

const host = document.getElementById('capabilities');
if (host) {
  host.append(...capabilityTexts().map(section));
  highlightTarget();
  window.addEventListener('hashchange', highlightTarget);
}
