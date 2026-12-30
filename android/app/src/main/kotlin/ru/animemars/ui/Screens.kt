package ru.animemars.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.animemars.core.Title
import ru.animemars.theme.AppButton
import ru.animemars.theme.AppCard
import ru.animemars.theme.LocalUi
import ru.animemars.theme.hexColor

@Composable
fun AuthScreen(vm: AuthViewModel = viewModel()) {
    var register by rememberSaveable { mutableStateOf(false) }
    var login by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Logo(56)
        Spacer(Modifier.height(24.dp))
        AppCard(Modifier.fillMaxWidth().widthIn(max = 420.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (register) "Регистрация" else "Вход", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(login, { login = it }, Modifier.fillMaxWidth(), label = { Text("Логин") }, singleLine = true)
                PasswordField(password, "Пароль") { password = it }
                if (register) PasswordField(repeat, "Повторите пароль") { repeat = it }
                vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                AppButton(
                    if (vm.busy) "Подождите…" else if (register) "Создать аккаунт" else "Войти",
                    Modifier.fillMaxWidth(), enabled = !vm.busy,
                ) { vm.submit(register, login, password, repeat) }
                TextButton({ register = !register; vm.error = null }, Modifier.align(Alignment.CenterHorizontally)) {
                    Text(if (register) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться")
                }
                Text(
                    "Аккаунт хранится только на этом устройстве.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PasswordField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}

private enum class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Home("Главная", Icons.Default.Home),
    Catalog("Каталог", Icons.Default.GridView),
    Search("Поиск", Icons.Default.Search),
    Library("Моё", Icons.Default.Favorite),
    Settings("Настройки", Icons.Default.Settings),
}

@Composable
fun MainScreen() {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var customize by rememberSaveable { mutableStateOf(false) }
    var showDetails by rememberSaveable { mutableStateOf(false) }
    val details: DetailsViewModel = viewModel()
    val home: HomeViewModel = viewModel()
    val catalog: CatalogViewModel = viewModel()
    val search: SearchViewModel = viewModel()
    val open: (Title) -> Unit = { details.open(it); showDetails = true }

    // Сохраняет прокрутку списков при переходе в карточку и обратно.
    val holder = rememberSaveableStateHolder()
    if (showDetails && details.state != null) {
        BackHandler { showDetails = false }
        DetailsScreen(details) { showDetails = false }
        return
    }
    if (customize) {
        BackHandler { customize = false }
        CustomizeScreen { customize = false }
        return
    }
    BackHandler(tab != Tab.Home) { tab = Tab.Home }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            NavigationBar(containerColor = hexColor(LocalUi.current.palette.navBar).copy(alpha = 0.95f)) {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it, onClick = { tab = it },
                        icon = { Icon(it.icon, it.label) },
                        label = { Text(it.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            holder.SaveableStateProvider(tab.name) {
            when (tab) {
                Tab.Home -> TitleGrid(home.state, open, { home.reload() }, home::loadMore) {
                    Column {
                        Logo()
                        Text("Новинки", Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
                Tab.Catalog -> CatalogScreen(catalog, open)
                Tab.Search -> TitleGrid(
                    search.state, open, { search.reload() }, {},
                    empty = if (search.query.trim().length < 2) "Введите название аниме" else "Ничего не найдено",
                ) {
                    OutlinedTextField(
                        search.query, search::onQuery, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Поиск по всем источникам") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (search.query.isNotEmpty()) IconButton({ search.onQuery("") }) { Icon(Icons.Default.Close, "Очистить") }
                        },
                    )
                }
                Tab.Library -> LibraryScreen(open)
                Tab.Settings -> SettingsScreen { customize = true }
            }
            }
        }
    }
}

@Composable
private fun CatalogScreen(vm: CatalogViewModel, open: (Title) -> Unit) {
    val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    TitleGrid(vm.state, open, { vm.reload() }, vm::loadMore) {
        Column {
            Text("Каталог", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Picker("Жанр", vm.genre, vm.genres) { vm.filter(it, vm.year) }
                Picker("Год", vm.year?.toString(), (year downTo 1990).map { it.toString() }) {
                    vm.filter(vm.genre, it?.toInt())
                }
            }
        }
    }
}

@Composable
fun Picker(label: String, selected: String?, options: List<String>, onSelect: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null, onClick = { expanded = true },
            label = { Text(selected ?: "$label: все") },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
        )
        DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 360.dp)) {
            DropdownMenuItem({ Text("Все") }, { expanded = false; onSelect(null) })
            options.forEach { o -> DropdownMenuItem({ Text(o) }, { expanded = false; onSelect(o) }) }
        }
    }
}
