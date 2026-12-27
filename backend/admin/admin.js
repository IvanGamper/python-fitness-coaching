"use strict";

const element = id => document.getElementById(id);
const login = element("login");
const editor = element("editor");
const customers = element("customers");
const fields = element("editor-fields");
const days = element("days");
const newAccount = element("new-account");
const loginStatus = element("login-status");
const editorStatus = element("editor-status");
const base = "/api/v1/admin/customers";
let token = "";
let selected = null;
let busy = false;

function status(node, message, error = false) {
  node.textContent = message;
  node.classList.toggle("error", error);
}

async function request(path, method = "GET", data, accessToken = token) {
  const headers = { Accept: "application/json" };
  if (accessToken) headers.Authorization = "Bearer " + accessToken;
  if (data !== undefined) headers["Content-Type"] = "application/json";
  const response = await fetch(path, {
    method, headers, body: data === undefined ? undefined : JSON.stringify(data),
    cache: "no-store"
  });
  const result = await response.json().catch(() => null);
  if (!response.ok) {
    const message = typeof result?.detail === "string" ? result.detail : "Die Anfrage ist fehlgeschlagen.";
    throw Object.assign(new Error(message), { status: response.status });
  }
  return result;
}

function logout() {
  token = "";
  selected = null;
  customers.replaceChildren();
  days.replaceChildren();
  editor.reset();
  editor.hidden = true;
  element("empty").hidden = false;
  status(editorStatus, "");
  status(loginStatus, "");
  element("workspace").hidden = true;
  element("logout").hidden = true;
  login.hidden = false;
}

async function run(action, target) {
  if (busy) return;
  busy = true;
  fields.disabled = true;
  login.querySelector("button").disabled = true;
  element("logout").disabled = true;
  element("add-customer").disabled = true;
  status(target, "");
  try {
    await action();
  } catch (error) {
    if (token && error.status === 401) {
      logout();
      status(loginStatus, "Deine Sitzung ist abgelaufen. Melde dich erneut an.", true);
    } else {
      status(target, error.message, true);
    }
  } finally {
    busy = false;
    fields.disabled = false;
    login.querySelector("button").disabled = false;
    element("logout").disabled = false;
    element("add-customer").disabled = false;
  }
}

function showCustomers(items) {
  customers.replaceChildren();
  for (const customer of items) {
    const row = document.createElement("li");
    const button = document.createElement("button");
    button.type = "button";
    button.className = "secondary";
    button.dataset.id = customer.id;
    button.textContent = customer.email;
    button.addEventListener("click", () => run(async () => {
      const plan = await request(base + "/" + customer.id + "/training-plan");
      openEditor(customer, plan);
    }, editorStatus));
    row.append(button);
    customers.append(row);
  }
  markSelected();
}

function markSelected() {
  for (const button of customers.querySelectorAll("button")) {
    if (button.dataset.id === String(selected?.id)) button.setAttribute("aria-current", "true");
    else button.removeAttribute("aria-current");
  }
}

function addExercise(container, exercise = {}) {
  const row = element("exercise-template").content.firstElementChild.cloneNode(true);
  row.querySelector("[data-name]").value = exercise.name ?? "";
  row.querySelector("[data-sets]").value = exercise.sets ?? 3;
  row.querySelector("[data-reps]").value = exercise.reps ?? "";
  row.querySelector("[data-instructions]").value = exercise.instructions ?? "";
  if (exercise.video_path) row.dataset.videoPath = exercise.video_path;
  row.querySelector("[data-remove-exercise]").addEventListener("click", () => row.remove());
  container.append(row);
}

function addDay(day = { name: "", exercises: [{}] }) {
  const card = element("day-template").content.firstElementChild.cloneNode(true);
  card.querySelector("[data-day-name]").value = day.name;
  const exercises = card.querySelector("[data-exercises]");
  for (const exercise of day.exercises) addExercise(exercises, exercise);
  card.querySelector("[data-add-exercise]").addEventListener("click", () => addExercise(exercises));
  card.querySelector("[data-remove-day]").addEventListener("click", () => card.remove());
  days.append(card);
}

function openEditor(customer, plan = { name: "", days: [{ name: "Einheit 1", exercises: [{}] }] }) {
  selected = customer;
  editor.reset();
  newAccount.hidden = customer !== null;
  editor.elements.email.required = customer === null;
  editor.elements.password.required = customer === null;
  editor.elements.planName.value = plan.name;
  days.replaceChildren();
  for (const day of plan.days) addDay(day);
  element("editor-heading").textContent = customer ? customer.email : "Neuer Kunde";
  element("save").textContent = customer ? "Plan speichern" : "Konto und Plan anlegen";
  element("empty").hidden = true;
  editor.hidden = false;
  markSelected();
  element("editor-heading").focus();
}

function readPlan() {
  const value = (node, selector) => node.querySelector(selector).value.trim();
  return {
    name: editor.elements.planName.value.trim(),
    days: Array.from(days.children, day => ({
      name: value(day, "[data-day-name]"),
      exercises: Array.from(day.querySelector("[data-exercises]").children, exercise => ({
        name: value(exercise, "[data-name]"),
        sets: Number(value(exercise, "[data-sets]")),
        reps: value(exercise, "[data-reps]"),
        instructions: value(exercise, "[data-instructions]"),
        video_path: exercise.dataset.videoPath ?? null
      }))
    }))
  };
}

login.addEventListener("submit", event => {
  event.preventDefault();
  run(async () => {
    const credentials = { email: login.elements.email.value, password: login.elements.password.value };
    login.elements.password.value = "";
    const session = await request("/api/v1/auth/login", "POST", credentials, "");
    const items = await request(base, "GET", undefined, session.access_token);
    token = session.access_token;
    showCustomers(items);
    login.hidden = true;
    element("workspace").hidden = false;
    element("logout").hidden = false;
    element("add-customer").focus();
  }, loginStatus);
});

element("logout").addEventListener("click", logout);
element("add-customer").addEventListener("click", () => {
  if (busy) return;
  status(editorStatus, "");
  openEditor(null);
});
element("add-day").addEventListener("click", () => addDay());

editor.addEventListener("submit", event => {
  event.preventDefault();
  run(async () => {
    const plan = readPlan();
    if (selected) {
      await request(base + "/" + selected.id + "/training-plan", "PUT", plan);
      status(editorStatus, "Trainingsplan gespeichert.");
    } else {
      const customer = await request(base, "POST", {
        email: editor.elements.email.value, password: editor.elements.password.value, plan
      });
      openEditor(customer, plan);
      status(editorStatus, "Konto und Trainingsplan gespeichert.");
      showCustomers(await request(base));
    }
  }, editorStatus);
});
